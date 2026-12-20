package cn.pixelstudio;
import org.springframework.stereotype.Repository;
import org.springframework.jdbc.core.JdbcTemplate;
@Repository
class RecoveryRepository {
    private final JdbcTemplate jdbc;
    RecoveryRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    void failInterruptedJobs(){
        jdbc.update("UPDATE generation_jobs SET status='FAILED',error_summary='Interrupted by server restart',updated_at=CURRENT_TIMESTAMP WHERE status='RUNNING'");
    }
}
