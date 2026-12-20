package cn.pixelstudio;

import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GenerationService {
    private final GenerationRepository repository;
    private final AnimationService animations;
    private final TransactionTemplate tx;
    GenerationService(GenerationRepository repository,AnimationService animations,org.springframework.transaction.PlatformTransactionManager manager){
        this.repository=repository;this.animations=animations;this.tx=new TransactionTemplate(manager);
    }
    public record Job(long id,String status,String parameters,String errorSummary){}
    record Snapshot(byte[] source,byte[] result,int width,int height,int columns,String durations){}
    private ResponseStatusException conflict(String text){return new ResponseStatusException(HttpStatus.CONFLICT,text);}
    public List<Job> list(String owner,long project,long animation){
        animations.get(owner,project,animation);
        return repository.list(animation);
    }
    private Job get(String owner,long project,long animation,long job){
        animations.get(owner,project,animation);
        return repository.find(animation,job)
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    @Transactional public Job enqueue(String owner,long project,long animation,int step){
        animations.get(owner,project,animation);
        String status=repository.lockStatus(animation);
        if(!"DRAFT".equals(status))throw conflict("Only draft animations may be processed");
        if(repository.countAssets(animation)==0)throw conflict("Upload a sprite sheet first");
        long job=repository.insertJob(animation,Integer.toString(step));
        repository.saveSource(job,animation);
        return get(owner,project,animation,job);
    }
    public Job cancel(String owner,long project,long animation,long job){
        get(owner,project,animation,job);
        if(repository.cancelQueued(animation,job)!=1)
            throw conflict("Only queued tasks can be cancelled");
        return get(owner,project,animation,job);
    }
    @Transactional public Job retry(String owner,long project,long animation,long job){
        get(owner,project,animation,job);
        String status=repository.lockStatus(animation);
        if(!"DRAFT".equals(status))throw conflict("Only draft tasks may be retried");
        if(repository.retryFailed(animation,job)!=1)
            throw conflict("Only failed tasks can be retried");
        return get(owner,project,animation,job);
    }
    // Deliberate, explicit start. Processing occurs outside the short claim transaction.
    public Job run(String owner,long project,long animation,long job){
        var item=get(owner,project,animation,job);
        if(repository.claimQueued(animation,job)==0)throw conflict("Job is not queued");
        try {
            Snapshot s=repository.snapshot(job);
            byte[] output=quantize(s.source(),Integer.parseInt(item.parameters()));
            tx.executeWithoutResult(t->{
                if(repository.completeRunning(job)!=1)throw conflict("Job changed");
                repository.saveResult(job,output);
            });
        }catch(Exception e){
            repository.failRunning(job,"Image processing failed");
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
        return repository.snapshot(job).source();
    }
    public byte[] result(String owner,long project,long animation,long job){
        if(!get(owner,project,animation,job).status().equals("SUCCEEDED"))throw conflict("No completed result");
        return repository.snapshot(job).result();
    }
    @Transactional public void apply(String owner,long project,long animation,long job){
        if(!get(owner,project,animation,job).status().equals("SUCCEEDED"))throw conflict("No completed result");
        String status=repository.lockStatus(animation);
        if(!"DRAFT".equals(status))throw conflict("Only draft material may change");
        var s=repository.snapshot(job);
        var current=repository.currentAsset(animation);
        if(!Arrays.equals(s.source(),current.source())||s.width()!=current.width()||s.height()!=current.height()||s.columns()!=current.columns()||!s.durations().equals(current.durations()))throw conflict("Draft changed since job was queued");
        repository.updateAsset(animation,s.result());
        repository.touchAnimation(animation);
    }
}
