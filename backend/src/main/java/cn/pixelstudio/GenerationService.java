package cn.pixelstudio;

import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GenerationService {
    private final JdbcTemplate jdbc;
    private final AnimationService animations;
    private final TransactionTemplate tx;
    GenerationService(JdbcTemplate jdbc,AnimationService animations,org.springframework.transaction.PlatformTransactionManager manager){
        this.jdbc=jdbc;this.animations=animations;this.tx=new TransactionTemplate(manager);
    }
    public record Job(long id,String status,String parameters,String errorSummary){}
    record Snapshot(byte[] source,byte[] result,int width,int height,int columns,String durations){}
    private ResponseStatusException conflict(String text){return new ResponseStatusException(HttpStatus.CONFLICT,text);}
    public List<Job> list(String owner,long project,long animation){
        animations.get(owner,project,animation);
        return jdbc.query("SELECT id,status,parameters,error_summary FROM generation_jobs WHERE animation_id=? ORDER BY id DESC",(r,n)->new Job(r.getLong(1),r.getString(2),r.getString(3),r.getString(4)),animation);
    }
    private Job get(String owner,long project,long animation,long job){
        animations.get(owner,project,animation);
        return jdbc.query("SELECT id,status,parameters,error_summary FROM generation_jobs WHERE id=? AND animation_id=?",
            (r,n)->new Job(r.getLong(1),r.getString(2),r.getString(3),r.getString(4)),job,animation).stream().findFirst()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    private Snapshot snapshot(long job){
        return jdbc.queryForObject("SELECT source_png,result_png,cell_width,cell_height,columns_count,durations FROM generation_job_assets WHERE job_id=?",
          (r,n)->new Snapshot(r.getBytes(1),r.getBytes(2),r.getInt(3),r.getInt(4),r.getInt(5),r.getString(6)),job);
    }
    @Transactional public Job enqueue(String owner,long project,long animation,int step){
        animations.get(owner,project,animation);
        String status=jdbc.queryForObject("SELECT status FROM animations WHERE id=? FOR UPDATE",String.class,animation);
        if(!"DRAFT".equals(status))throw conflict("Only draft animations may be processed");
        if(jdbc.queryForObject("SELECT COUNT(*) FROM animation_assets WHERE animation_id=?",Integer.class,animation)==0)throw conflict("Upload a sprite sheet first");
        var keys=new GeneratedKeyHolder();
        jdbc.update(c->{var s=c.prepareStatement("INSERT INTO generation_jobs(animation_id,parameters) VALUES (?,?)",new String[]{"id"});s.setLong(1,animation);s.setString(2,Integer.toString(step));return s;},keys);
        long job=keys.getKey().longValue();
        jdbc.update("INSERT INTO generation_job_assets(job_id,source_png,cell_width,cell_height,columns_count,durations) SELECT ?,png,cell_width,cell_height,columns_count,durations FROM animation_assets WHERE animation_id=?",job,animation);
        return get(owner,project,animation,job);
    }
    public Job cancel(String owner,long project,long animation,long job){
        get(owner,project,animation,job);
        if(jdbc.update("UPDATE generation_jobs SET status='CANCELLED',updated_at=CURRENT_TIMESTAMP WHERE id=? AND animation_id=? AND status='QUEUED'",job,animation)!=1)
            throw conflict("Only queued tasks can be cancelled");
        return get(owner,project,animation,job);
    }
    @Transactional public Job retry(String owner,long project,long animation,long job){
        get(owner,project,animation,job);
        String status=jdbc.queryForObject("SELECT status FROM animations WHERE id=? FOR UPDATE",String.class,animation);
        if(!"DRAFT".equals(status))throw conflict("Only draft tasks may be retried");
        if(jdbc.update("UPDATE generation_jobs SET status='QUEUED',error_summary=NULL,updated_at=CURRENT_TIMESTAMP WHERE id=? AND animation_id=? AND status='FAILED'",job,animation)!=1)
            throw conflict("Only failed tasks can be retried");
        return get(owner,project,animation,job);
    }
    // Deliberate, explicit start. Processing occurs outside the short claim transaction.
    public Job run(String owner,long project,long animation,long job){
        var item=get(owner,project,animation,job);
        if(jdbc.update("UPDATE generation_jobs SET status='RUNNING',updated_at=CURRENT_TIMESTAMP WHERE id=? AND animation_id=? AND status='QUEUED'",job,animation)==0)throw conflict("Job is not queued");
        try {
            Snapshot s=snapshot(job);
            byte[] output=quantize(s.source(),Integer.parseInt(item.parameters()));
            tx.executeWithoutResult(t->{
                if(jdbc.update("UPDATE generation_jobs SET status='SUCCEEDED',updated_at=CURRENT_TIMESTAMP WHERE id=? AND status='RUNNING'",job)!=1)throw conflict("Job changed");
                jdbc.update("UPDATE generation_job_assets SET result_png=? WHERE job_id=?",output,job);
            });
        }catch(Exception e){
            jdbc.update("UPDATE generation_jobs SET status='FAILED',error_summary='Image processing failed',updated_at=CURRENT_TIMESTAMP WHERE id=? AND status='RUNNING'",job);
        }
        return get(owner,project,animation,job);
    }
    static byte[] quantize(byte[] input,int step)throws IOException{
        var src=ImageIO.read(new ByteArrayInputStream(input));
        var output=new java.awt.image.BufferedImage(src.getWidth(),src.getHeight(),java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<src.getHeight();y++)for(int x=0;x<src.getWidth();x++){
            int p=src.getRGB(x,y),a=p>>>24;
            if(a==0){output.setRGB(x,y,p);continue;}
            int r=channel(p>>>16&255,step),g=channel(p>>>8&255,step),b=channel(p&255,step);
            output.setRGB(x,y,(a<<24)|(r<<16)|(g<<8)|b);
        }
        var bytes=new ByteArrayOutputStream();ImageIO.write(output,"png",bytes);
        if(bytes.size()>8*1024*1024)throw new IOException("Result exceeds limit");
        return bytes.toByteArray();
    }
    private static int channel(int v,int step){return Math.min(255,((v+step/2)/step)*step);}
    public byte[] source(String owner,long project,long animation,long job){
        get(owner,project,animation,job);
        return snapshot(job).source();
    }
    public byte[] result(String owner,long project,long animation,long job){
        if(!get(owner,project,animation,job).status().equals("SUCCEEDED"))throw conflict("No completed result");
        return snapshot(job).result();
    }
    @Transactional public void apply(String owner,long project,long animation,long job){
        if(!get(owner,project,animation,job).status().equals("SUCCEEDED"))throw conflict("No completed result");
        String status=jdbc.queryForObject("SELECT status FROM animations WHERE id=? FOR UPDATE",String.class,animation);
        if(!"DRAFT".equals(status))throw conflict("Only draft material may change");
        var s=snapshot(job);
        var current=jdbc.queryForObject("SELECT png,cell_width,cell_height,columns_count,durations FROM animation_assets WHERE animation_id=?",
           (r,n)->new Snapshot(r.getBytes(1),null,r.getInt(2),r.getInt(3),r.getInt(4),r.getString(5)),animation);
        if(!Arrays.equals(s.source(),current.source())||s.width()!=current.width()||s.height()!=current.height()||s.columns()!=current.columns()||!s.durations().equals(current.durations()))throw conflict("Draft changed since job was queued");
        jdbc.update("UPDATE animation_assets SET png=? WHERE animation_id=?",s.result(),animation);
        jdbc.update("UPDATE animations SET updated_at=CURRENT_TIMESTAMP WHERE id=?",animation);
    }
}
