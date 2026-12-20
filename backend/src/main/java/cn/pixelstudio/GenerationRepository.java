package cn.pixelstudio;

import cn.pixelstudio.GenerationService.Job;
import cn.pixelstudio.GenerationService.Snapshot;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import java.util.Optional;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
class GenerationRepository {
    private final JdbcTemplate jdbc;

    GenerationRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    List<Job> list(long animation) {
        return jdbc.query("SELECT id,status,parameters,error_summary FROM generation_jobs WHERE animation_id=? ORDER BY id DESC",(r,n)->new Job(r.getLong(1),r.getString(2),r.getString(3),r.getString(4)),animation);
    }

    Optional<Job> find(long animation,long job) {
        return jdbc.query("SELECT id,status,parameters,error_summary FROM generation_jobs WHERE id=? AND animation_id=?",
            (r,n)->new Job(r.getLong(1),r.getString(2),r.getString(3),r.getString(4)),job,animation).stream().findFirst();
    }

    Snapshot snapshot(long job){
        return jdbc.queryForObject("SELECT source_png,result_png,cell_width,cell_height,columns_count,durations FROM generation_job_assets WHERE job_id=?",
          (r,n)->new Snapshot(r.getBytes(1),r.getBytes(2),r.getInt(3),r.getInt(4),r.getInt(5),r.getString(6)),job);
    }

    String lockStatus(long animation) {
        return jdbc.queryForObject("SELECT status FROM animations WHERE id=? FOR UPDATE",String.class,animation);
    }

    int countAssets(long animation) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM animation_assets WHERE animation_id=?",Integer.class,animation);
    }

    long insertJob(long animation,String parameters) {
        var keys=new GeneratedKeyHolder();
        jdbc.update(c -> {
            var s=c.prepareStatement("INSERT INTO generation_jobs(animation_id,parameters) VALUES (?,?)",new String[]{"id"});
            s.setLong(1,animation);
            s.setString(2,parameters);
            return s;
        },keys);
        return keys.getKey().longValue();
    }

    void saveSource(long job,long animation) {
        jdbc.update("INSERT INTO generation_job_assets(job_id,source_png,cell_width,cell_height,columns_count,durations) SELECT ?,png,cell_width,cell_height,columns_count,durations FROM animation_assets WHERE animation_id=?",job,animation);
    }

    int cancelQueued(long animation,long job) {
        return jdbc.update("UPDATE generation_jobs SET status='CANCELLED',updated_at=CURRENT_TIMESTAMP WHERE id=? AND animation_id=? AND status='QUEUED'",job,animation);
    }

    int retryFailed(long animation,long job) {
        return jdbc.update("UPDATE generation_jobs SET status='QUEUED',error_summary=NULL,updated_at=CURRENT_TIMESTAMP WHERE id=? AND animation_id=? AND status='FAILED'",job,animation);
    }

    int claimQueued(long animation,long job) {
        return jdbc.update("UPDATE generation_jobs SET status='RUNNING',updated_at=CURRENT_TIMESTAMP WHERE id=? AND animation_id=? AND status='QUEUED'",job,animation);
    }

    int completeRunning(long job) {
        return jdbc.update("UPDATE generation_jobs SET status='SUCCEEDED',updated_at=CURRENT_TIMESTAMP WHERE id=? AND status='RUNNING'",job);
    }

    void saveResult(long job,byte[] output) {
        jdbc.update("UPDATE generation_job_assets SET result_png=? WHERE job_id=?",output,job);
    }

    void failRunning(long job,String summary) {
        jdbc.update("UPDATE generation_jobs SET status='FAILED',error_summary=?,updated_at=CURRENT_TIMESTAMP WHERE id=? AND status='RUNNING'",summary,job);
    }

    Snapshot currentAsset(long animation) {
        return jdbc.queryForObject("SELECT png,cell_width,cell_height,columns_count,durations FROM animation_assets WHERE animation_id=?",
           (r,n)->new Snapshot(r.getBytes(1),null,r.getInt(2),r.getInt(3),r.getInt(4),r.getString(5)),animation);
    }

    void updateAsset(long animation,byte[] result) {
        jdbc.update("UPDATE animation_assets SET png=? WHERE animation_id=?",result,animation);
    }

    void touchAnimation(long animation) {
        jdbc.update("UPDATE animations SET updated_at=CURRENT_TIMESTAMP WHERE id=?",animation);
    }
}
