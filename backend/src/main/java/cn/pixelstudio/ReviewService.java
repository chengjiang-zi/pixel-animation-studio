package cn.pixelstudio;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
public class ReviewService {
    private final JdbcTemplate jdbc;
    private final AnimationService animations;
    ReviewService(JdbcTemplate jdbc,AnimationService animations){this.jdbc=jdbc;this.animations=animations;}
    public record Reviewer(long id,String username){}
    public record Review(long id,String projectName,String name,int revision,int frameCount,int fps,String status,String reviewNote){}
    public List<Reviewer> reviewers(String owner){
        return jdbc.query("SELECT DISTINCT u.id,u.username FROM users u JOIN user_roles ur ON u.id=ur.user_id JOIN role_permissions rp ON ur.role_id=rp.role_id JOIN permissions p ON rp.permission_id=p.id WHERE u.enabled=TRUE AND p.code='ANIMATION_REVIEW' AND u.username<>? ORDER BY u.id",(r,n)->new Reviewer(r.getLong(1),r.getString(2)),owner);
    }
    @Transactional public AnimationService.Animation submit(String owner,long project,long id,long reviewer){
        var a=animations.get(owner,project,id);
        jdbc.queryForObject("SELECT id FROM animations WHERE id=? FOR UPDATE",Long.class,id);
        if(jdbc.queryForObject("SELECT COUNT(*) FROM animation_assets WHERE animation_id=?",Integer.class,id)==0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Animation must have frames");
        if(reviewers(owner).stream().noneMatch(r->r.id()==reviewer)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid reviewer");
        if(jdbc.update("UPDATE animations SET status='IN_REVIEW',reviewer_id=?,review_note=NULL,updated_at=CURRENT_TIMESTAMP WHERE id=? AND project_id=? AND status='DRAFT'",reviewer,id,project)==0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Only drafts can be submitted");
        return animations.get(owner,project,id);
    }
    public List<Review> queue(String reviewer){
        return jdbc.query("SELECT a.id,p.name AS project_name,a.name,a.revision,a.frame_count,a.fps,a.status,a.review_note FROM animations a JOIN projects p ON p.id=a.project_id JOIN users u ON u.id=a.reviewer_id WHERE u.username=? ORDER BY a.id DESC",
            (r,n)->new Review(r.getLong("id"),r.getString("project_name"),r.getString("name"),r.getInt("revision"),r.getInt("frame_count"),r.getInt("fps"),r.getString("status"),r.getString("review_note")),reviewer);
    }
    @Transactional public void decide(String reviewer,long id,boolean approve,String note){
        var review=queue(reviewer).stream().filter(r->r.id()==id).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(!approve && note.isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Rejection requires feedback");
        if(!review.status().equals("IN_REVIEW")||jdbc.update("UPDATE animations SET status=?,review_note=?,updated_at=CURRENT_TIMESTAMP WHERE id=? AND status='IN_REVIEW' AND reviewer_id=(SELECT id FROM users WHERE username=?)",approve?"APPROVED":"REJECTED",note,id,reviewer)==0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Review already decided");
    }
    @Transactional public AnimationService.Animation revise(String owner,long project,long id){
        var a=animations.get(owner,project,id);
        // Serialize revision creation for this immutable predecessor.
        jdbc.queryForObject("SELECT id FROM animations WHERE id=? FOR UPDATE",Long.class,id);
        if(!List.of("APPROVED","REJECTED").contains(a.status()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Only reviewed animations can be revised");
        if(jdbc.queryForObject("SELECT COUNT(*) FROM animation_revision_links WHERE previous_id=?",Integer.class,id)>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Revision already exists");
        var keys=new GeneratedKeyHolder();
        jdbc.update(c->{var s=c.prepareStatement("INSERT INTO animations(project_id,name,revision,frame_count,fps) VALUES (?,?,?,?,?)",new String[]{"id"});s.setLong(1,project);s.setString(2,a.name());s.setInt(3,a.revision()+1);s.setInt(4,a.frameCount());s.setInt(5,a.fps());return s;},keys);
        long next=keys.getKey().longValue();
        jdbc.update("INSERT INTO animation_revision_links(animation_id,previous_id) VALUES (?,?)",next,id);
        jdbc.update("INSERT INTO animation_assets(animation_id,png,cell_width,cell_height,columns_count,durations) SELECT ?,png,cell_width,cell_height,columns_count,durations FROM animation_assets WHERE animation_id=?",next,id);
        return animations.get(owner,project,next);
    }
}
