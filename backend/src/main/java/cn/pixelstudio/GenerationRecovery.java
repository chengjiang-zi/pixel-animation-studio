package cn.pixelstudio;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
@Component
class GenerationRecovery implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    GenerationRecovery(JdbcTemplate jdbc){this.jdbc=jdbc;}
    public void run(org.springframework.boot.ApplicationArguments args){
        jdbc.update("UPDATE generation_jobs SET status='FAILED',error_summary='Interrupted by server restart',updated_at=CURRENT_TIMESTAMP WHERE status='RUNNING'");
    }
}
