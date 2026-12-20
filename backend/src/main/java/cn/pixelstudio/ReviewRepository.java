package cn.pixelstudio;

import cn.pixelstudio.ReviewService.Reviewer;
import cn.pixelstudio.ReviewService.Review;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
class ReviewRepository implements cn.pixelstudio.review.ReviewWorkflow.Store {
    private final JdbcTemplate jdbc;

    ReviewRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    List<Reviewer> reviewers(String owner) {
        return jdbc.query("SELECT DISTINCT u.id,u.username FROM users u JOIN user_roles ur ON u.id=ur.user_id JOIN role_permissions rp ON ur.role_id=rp.role_id JOIN permissions p ON rp.permission_id=p.id WHERE u.enabled=TRUE AND p.code='ANIMATION_REVIEW' AND u.username<>? ORDER BY u.id",(r,n)->new Reviewer(r.getLong(1),r.getString(2)),owner);
    }

    @Override
    public boolean eligible(String owner, long reviewer) {
        return reviewers(owner).stream().anyMatch(r -> r.id() == reviewer);
    }

    @Override
    public void lockAnimation(long id) {
        jdbc.queryForObject("SELECT id FROM animations WHERE id=? FOR UPDATE",Long.class,id);
    }

    @Override
    public int countAssets(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM animation_assets WHERE animation_id=?",Integer.class,id);
    }

    @Override
    public int submitDraft(long project,long id,long reviewer) {
        return jdbc.update("UPDATE animations SET status='IN_REVIEW',reviewer_id=?,review_note=NULL,updated_at=CURRENT_TIMESTAMP WHERE id=? AND project_id=? AND status='DRAFT'",reviewer,id,project);
    }

    @Override
    public String assignedStatus(String reviewer, long id) {
        return jdbc.query("SELECT a.status FROM animations a JOIN users u ON u.id=a.reviewer_id WHERE u.username=? AND a.id=?",
            (r,n) -> r.getString(1), reviewer, id).stream().findFirst().orElse(null);
    }

    List<Review> queue(String reviewer, long offset, int size, String status) {
        return jdbc.query("SELECT a.id,p.name AS project_name,a.name,a.revision,a.frame_count,a.fps,a.status,a.review_note FROM animations a JOIN projects p ON p.id=a.project_id JOIN users u ON u.id=a.reviewer_id WHERE u.username=? AND (?='' OR a.status=?) ORDER BY a.id DESC LIMIT ? OFFSET ?",
            (r,n)->new Review(r.getLong("id"),r.getString("project_name"),r.getString("name"),r.getInt("revision"),r.getInt("frame_count"),r.getInt("fps"),r.getString("status"),r.getString("review_note")),reviewer,status,status,size,offset);
    }

    @Override
    public int decidePending(String reviewer,long id,String status,String note) {
        return jdbc.update("UPDATE animations SET status=?,review_note=?,updated_at=CURRENT_TIMESTAMP WHERE id=? AND status='IN_REVIEW' AND reviewer_id=(SELECT id FROM users WHERE username=?)",status,note,id,reviewer);
    }

    @Override
    public int countRevisions(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM animation_revision_links WHERE previous_id=?",Integer.class,id);
    }

    @Override
    public long insertRevision(long project,String name,int revision,int frameCount,int fps) {
        var keys=new GeneratedKeyHolder();
        jdbc.update(c -> {
            var s=c.prepareStatement("INSERT INTO animations(project_id,name,revision,frame_count,fps) VALUES (?,?,?,?,?)",new String[]{"id"});
            s.setLong(1,project);
            s.setString(2,name);
            s.setInt(3,revision);
            s.setInt(4,frameCount);
            s.setInt(5,fps);
            return s;
        },keys);
        return keys.getKey().longValue();
    }

    @Override
    public void linkRevision(long next,long id) {
        jdbc.update("INSERT INTO animation_revision_links(animation_id,previous_id) VALUES (?,?)",next,id);
    }

    @Override
    public void copyAssets(long next,long id) {
        jdbc.update("INSERT INTO animation_assets(animation_id,png,cell_width,cell_height,columns_count,durations) SELECT ?,png,cell_width,cell_height,columns_count,durations FROM animation_assets WHERE animation_id=?",next,id);
    }
}
