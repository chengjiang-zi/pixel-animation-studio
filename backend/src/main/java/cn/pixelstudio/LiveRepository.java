package cn.pixelstudio;

import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class LiveRepository {
    private final JdbcTemplate jdbc;

    LiveRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}

    Optional<Long> reviewerId(long animationId){
        return jdbc.queryForList("SELECT reviewer_id FROM animations WHERE id=? AND reviewer_id IS NOT NULL",
            Long.class,animationId).stream().findFirst();
    }

    Optional<Long> ownerId(long animationId){
        return jdbc.queryForList("SELECT p.owner_id FROM projects p JOIN animations a ON a.project_id=p.id WHERE a.id=?",
            Long.class,animationId).stream().findFirst();
    }
}
