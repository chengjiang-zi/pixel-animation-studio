package cn.pixelstudio;

import cn.pixelstudio.AnimationService.Animation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
class AnimationRepository {
    private static final String SEARCH = " WHERE project_id=? AND LOCATE(LOWER(?),LOWER(name))>0";
    private static final RowMapper<Animation> MAPPER = (r,n) -> new Animation(
        r.getLong("id"),r.getLong("project_id"),r.getString("name"),r.getInt("revision"),
        r.getInt("frame_count"),r.getInt("fps"),r.getString("status"),
        r.getObject("reviewer_id",Long.class),r.getString("review_note"));
    private final JdbcTemplate jdbc;

    AnimationRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    List<Animation> list(long projectId) {
        return jdbc.query("SELECT * FROM animations WHERE project_id=? ORDER BY id DESC",MAPPER,projectId);
    }

    long count(long projectId,String query) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM animations"+SEARCH,Long.class,projectId,query);
    }

    List<Animation> page(long projectId,String query,int limit,int offset) {
        return jdbc.query("SELECT * FROM animations"+SEARCH+" ORDER BY id DESC LIMIT ? OFFSET ?",MAPPER,projectId,query,limit,offset);
    }

    Optional<Animation> find(long projectId,long id) {
        return jdbc.query("SELECT * FROM animations WHERE id=? AND project_id=?",MAPPER,id,projectId).stream().findFirst();
    }

    long insert(long projectId,String name,int frameCount,int fps) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(c -> {
            var s = c.prepareStatement("INSERT INTO animations(project_id,name,frame_count,fps) VALUES (?,?,?,?)",new String[]{"id"});
            s.setLong(1,projectId);
            s.setString(2,name);
            s.setInt(3,frameCount);
            s.setInt(4,fps);
            return s;
        },keys);
        return keys.getKey().longValue();
    }

    void lock(long projectId,long id) {
        jdbc.queryForObject("SELECT id FROM animations WHERE id=? AND project_id=? FOR UPDATE",Long.class,id,projectId);
    }

    boolean hasAsset(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM animation_assets WHERE animation_id=?",Integer.class,id)>0;
    }

    boolean updateDraft(long projectId,long id,String name,int frameCount,int fps) {
        return jdbc.update("UPDATE animations SET name=?,frame_count=?,fps=?,updated_at=CURRENT_TIMESTAMP WHERE id=? AND project_id=? AND status='DRAFT'",name,frameCount,fps,id,projectId)>0;
    }

    boolean deleteDraft(long projectId,long id) {
        jdbc.update("DELETE FROM animation_assets WHERE animation_id=? AND EXISTS (SELECT 1 FROM animations WHERE id=? AND status='DRAFT')",id,id);
        jdbc.update("DELETE FROM animation_revision_links WHERE animation_id=? AND EXISTS (SELECT 1 FROM animations WHERE id=? AND status='DRAFT')",id,id);
        return jdbc.update("DELETE FROM animations WHERE id=? AND project_id=? AND status='DRAFT'",id,projectId)>0;
    }
}
