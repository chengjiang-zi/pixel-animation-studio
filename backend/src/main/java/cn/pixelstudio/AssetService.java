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
        jdbc.update("UPDATE animations SET frame_count=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",durations.size(),id);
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

    public byte[] export(String owner,long project,long id){
        animations.get(owner,project,id);
        var source=stored(id);var metadata=describe(source);var sheet=decode(source.png());
        try(var bytes=new ByteArrayOutputStream();var zip=new java.util.zip.ZipOutputStream(bytes)){
            var frames=new ArrayList<Map<String,Object>>();
            for(int i=0;i<metadata.durations().size();i++){
                int x=(i%source.columns())*source.width(),y=(i/source.columns())*source.height();
                String name=String.format(java.util.Locale.ROOT,"frames/%03d.png",i);
                zip.putNextEntry(new java.util.zip.ZipEntry(name));
                ImageIO.write(sheet.getSubimage(x,y,source.width(),source.height()),"png",zip);zip.closeEntry();
                frames.add(Map.of("file",name,"duration_ms",metadata.durations().get(i),"x",x,"y",y));
            }
            zip.putNextEntry(new java.util.zip.ZipEntry("sheet.png"));zip.write(source.png());zip.closeEntry();
            zip.putNextEntry(new java.util.zip.ZipEntry("animation.json"));
            zip.write(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsBytes(Map.of("width",source.width(),"height",source.height(),"frames",frames)));
            zip.closeEntry();zip.finish();return bytes.toByteArray();
        }catch(IOException e){throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"Export failed");}
    }

    public byte[] exportGodot(String owner,long project,long id){
        var animation=animations.get(owner,project,id);
        var source=stored(id);
        var durations=Arrays.stream(source.durations().split(",")).map(Integer::valueOf).toList();
        // Fixed resource name is safe and portable; neither user input nor an absolute path enters .tres.
        var tres=new StringBuilder("[gd_resource type=\"SpriteFrames\" load_steps="+(durations.size()+2)+" format=3]\n\n")
            .append("[ext_resource type=\"Texture2D\" path=\"sheet.png\" id=\"1_sheet\"]\n");
        for(int i=0;i<durations.size();i++){
            int x=i%source.columns()*source.width(),y=i/source.columns()*source.height();
            tres.append("\n[sub_resource type=\"AtlasTexture\" id=\"AtlasTexture_").append(i).append("\"]\n")
                .append("atlas = ExtResource(\"1_sheet\")\nregion = Rect2(")
                .append(x).append(", ").append(y).append(", ").append(source.width()).append(", ").append(source.height()).append(")\n")
                .append("filter_clip = true\n");
        }
        tres.append("\n[resource]\nanimations = [{\n\"frames\": [");
        for(int i=0;i<durations.size();i++){
            if(i>0)tres.append(", ");
            var relative=java.math.BigDecimal.valueOf((long)durations.get(i)*animation.fps(),3);
            tres.append("{\"duration\": ").append(relative.toPlainString())
                .append(", \"texture\": SubResource(\"AtlasTexture_").append(i).append("\")}");
        }
        tres.append("],\n\"loop\": true,\n\"name\": &\"animation\",\n\"speed\": ").append(animation.fps()).append(".0\n}]\n");
        try(var bytes=new ByteArrayOutputStream();var zip=new java.util.zip.ZipOutputStream(bytes)){
            zip.putNextEntry(new java.util.zip.ZipEntry("sheet.png"));zip.write(source.png());zip.closeEntry();
            zip.putNextEntry(new java.util.zip.ZipEntry("sprite_frames.tres"));
            zip.write(tres.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));zip.closeEntry();
            zip.finish();return bytes.toByteArray();
        }catch(IOException e){throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"Godot export failed");}
    }
}
