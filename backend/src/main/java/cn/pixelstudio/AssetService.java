package cn.pixelstudio;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AssetService {
    private final JdbcTemplate jdbc;
    private final AnimationService animations;
    AssetService(JdbcTemplate jdbc,AnimationService animations){this.jdbc=jdbc;this.animations=animations;}
    public record Asset(int width,int height,int columns,List<Integer> durations,long transparent,long partial,long opaque){}
    record Stored(byte[] png,int width,int height,int columns,String durations){}
    private ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
    private BufferedImage decode(byte[] bytes){
        if(bytes.length>8*1024*1024 || bytes.length<8 || !Arrays.equals(Arrays.copyOf(bytes,8),new byte[]{(byte)137,80,78,71,13,10,26,10}))throw bad("PNG required (max 8 MB)");
        try(var input=new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))){
            var readers=ImageIO.getImageReaders(input);
            if(!readers.hasNext())throw bad("Invalid PNG");
            var reader=readers.next();
            try{reader.setInput(input);int w=reader.getWidth(0),h=reader.getHeight(0);
                if(w<1||h<1||w>4096||h>4096||(long)w*h>4_194_304)throw bad("Image exceeds pixel limit");
                return reader.read(0);
            }finally{reader.dispose();}
        }catch(IOException e){throw bad("Invalid PNG");}
    }
    private Asset describe(Stored s){
        var image=decode(s.png());long t=0,p=0,o=0;
        for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++){
            int alpha=image.getRGB(x,y)>>>24;if(alpha==0)t++;else if(alpha==255)o++;else p++;
        }
        return new Asset(s.width(),s.height(),s.columns(),Arrays.stream(s.durations().split(",")).map(Integer::valueOf).toList(),t,p,o);
    }
    private Stored stored(long id){
        return jdbc.query("SELECT png,cell_width,cell_height,columns_count,durations FROM animation_assets WHERE animation_id=?",
            (r,n)->new Stored(r.getBytes(1),r.getInt(2),r.getInt(3),r.getInt(4),r.getString(5)),id).stream().findFirst()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"No material"));
    }
    @Transactional public Asset upload(String owner,long project,long id,byte[] png,int width,int height,List<Integer> durations){
        animations.get(owner,project,id);
        String status=jdbc.queryForObject("SELECT status FROM animations WHERE id=? FOR UPDATE",String.class,id);
        if(!"DRAFT".equals(status))throw new ResponseStatusException(HttpStatus.CONFLICT,"Only draft material can change");
        var image=decode(png);
        if(width<1||height<1||image.getWidth()%width!=0||image.getHeight()%height!=0)throw bad("Cell dimensions must divide image");
        int columns=image.getWidth()/width,capacity=columns*(image.getHeight()/height);
        if(durations.isEmpty()||durations.size()>256||durations.size()>capacity||durations.stream().anyMatch(d->d==null||d<1||d>60000))throw bad("Invalid frame durations");
        String timing=String.join(",",durations.stream().map(String::valueOf).toList());
        jdbc.update("DELETE FROM animation_assets WHERE animation_id=?",id);
        jdbc.update("INSERT INTO animation_assets(animation_id,png,cell_width,cell_height,columns_count,durations) VALUES (?,?,?,?,?,?)",id,png,width,height,columns,timing);
        jdbc.update("UPDATE animations SET frame_count=? WHERE id=?",durations.size(),id);
        return describe(new Stored(png,width,height,columns,timing));
    }
    public Asset metadata(String owner,long project,long id){animations.get(owner,project,id);return describe(stored(id));}
    public byte[] png(String owner,long project,long id){animations.get(owner,project,id);return stored(id).png();}
    private void assigned(String reviewer,long id){
        if(jdbc.queryForObject("SELECT COUNT(*) FROM animations a JOIN users u ON a.reviewer_id=u.id WHERE a.id=? AND u.username=?",Integer.class,id,reviewer)==0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    public Asset reviewMetadata(String reviewer,long id){assigned(reviewer,id);return describe(stored(id));}
    public byte[] reviewPng(String reviewer,long id){assigned(reviewer,id);return stored(id).png();}
}
