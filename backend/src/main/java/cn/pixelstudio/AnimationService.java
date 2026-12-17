package cn.pixelstudio;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
public class AnimationService {
    private final JdbcTemplate jdbc;
    private final ProjectService projects;
    AnimationService(JdbcTemplate jdbc, ProjectService projects) { this.jdbc=jdbc; this.projects=projects; }
    public record Animation(long id,long projectId,String name,int revision,int frameCount,int fps,String status,Long reviewerId,String reviewNote) {}
    private final RowMapper<Animation> mapper=(r,n)->new Animation(r.getLong("id"),r.getLong("project_id"),r.getString("name"),r.getInt("revision"),r.getInt("frame_count"),r.getInt("fps"),r.getString("status"),r.getObject("reviewer_id",Long.class),r.getString("review_note"));
    public List<Animation> list(String user,long projectId) {
        projects.get(user,projectId);
        return jdbc.query("SELECT * FROM animations WHERE project_id=? ORDER BY id DESC",mapper,projectId);
    }
    public Animation get(String user,long projectId,long id) {
        projects.get(user,projectId);
        return jdbc.query("SELECT * FROM animations WHERE id=? AND project_id=?",mapper,id,projectId).stream().findFirst()
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    @Transactional
    public Animation create(String user,long projectId,String name,int frameCount,int fps) {
        projects.get(user,projectId);
        var keys=new GeneratedKeyHolder();
        jdbc.update(c->{var s=c.prepareStatement("INSERT INTO animations(project_id,name,frame_count,fps) VALUES (?,?,?,?)",new String[]{"id"});s.setLong(1,projectId);s.setString(2,name);s.setInt(3,frameCount);s.setInt(4,fps);return s;},keys);
        return get(user,projectId,keys.getKey().longValue());
    }
    @Transactional
    public Animation update(String user,long projectId,long id,String name,int frameCount,int fps) {
        get(user,projectId,id);
        jdbc.queryForObject("SELECT id FROM animations WHERE id=? FOR UPDATE",Long.class,id);
        if(jdbc.queryForObject("SELECT COUNT(*) FROM animation_assets WHERE animation_id=?",Integer.class,id)>0) frameCount=get(user,projectId,id).frameCount();
        if(jdbc.update("UPDATE animations SET name=?,frame_count=?,fps=?,updated_at=CURRENT_TIMESTAMP WHERE id=? AND project_id=? AND status='DRAFT'",name,frameCount,fps,id,projectId)==0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Only drafts can be edited");
        return get(user,projectId,id);
    }
    @Transactional
    public void delete(String user,long projectId,long id) {
        get(user,projectId,id);
        try {
            jdbc.queryForObject("SELECT id FROM animations WHERE id=? AND project_id=? FOR UPDATE",Long.class,id,projectId);
            jdbc.update("DELETE FROM animation_assets WHERE animation_id=? AND EXISTS (SELECT 1 FROM animations WHERE id=? AND status='DRAFT')",id,id);
            jdbc.update("DELETE FROM animation_revision_links WHERE animation_id=? AND EXISTS (SELECT 1 FROM animations WHERE id=? AND status='DRAFT')",id,id);
            if(jdbc.update("DELETE FROM animations WHERE id=? AND project_id=? AND status='DRAFT'",id,projectId)==0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Only drafts can be deleted");
        } catch(DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Animation has generation records");
        }
    }
}
