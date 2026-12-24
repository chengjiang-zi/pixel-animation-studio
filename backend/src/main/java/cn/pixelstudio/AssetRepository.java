package cn.pixelstudio;

import cn.pixelstudio.AssetService.Stored;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
class AssetRepository {
    private final JdbcTemplate jdbc;

    AssetRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    Optional<Stored> find(long id) {
        return jdbc.query("SELECT png,cell_width,cell_height,columns_count,durations FROM animation_assets WHERE animation_id=?",
            (r,n)->new Stored(r.getBytes(1),r.getInt(2),r.getInt(3),r.getInt(4),r.getString(5)),id).stream().findFirst();
    }

    String lockStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM animations WHERE id=? FOR UPDATE",String.class,id);
    }

    void replace(long id,Stored asset) {
        // The caller holds the parent animation lock for this transaction.
        int changed = jdbc.update("""
            UPDATE animation_assets SET png=?,cell_width=?,cell_height=?,columns_count=?,
                durations=?,updated_at=CURRENT_TIMESTAMP WHERE animation_id=?
            """, asset.png(), asset.width(), asset.height(), asset.columns(), asset.durations(), id);
        if (changed > 0) return;
        // Some drivers report zero for a no-op update.
        if (jdbc.queryForObject("SELECT COUNT(*) FROM animation_assets WHERE animation_id=?",
                Integer.class, id) != 0) return;
        jdbc.update("INSERT INTO animation_assets(animation_id,png,cell_width,cell_height,columns_count,durations) VALUES (?,?,?,?,?,?)",id,asset.png(),asset.width(),asset.height(),asset.columns(),asset.durations());
    }

    void updateFrameCount(long id,int count) {
        jdbc.update("UPDATE animations SET frame_count=?,updated_at=CURRENT_TIMESTAMP WHERE id=?",count,id);
    }

    int countAssignments(String reviewer,long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM animations a JOIN users u ON a.reviewer_id=u.id WHERE a.id=? AND u.username=?",Integer.class,id,reviewer);
    }
}
