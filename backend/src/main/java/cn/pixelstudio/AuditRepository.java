package cn.pixelstudio;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.Instant;
import java.util.List;

@Repository
class AuditRepository {
    private final JdbcTemplate jdbc;
    AuditRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}

    record Entry(long id,String actor,String action,long animationId,Instant createdAt) {}
    record Page(List<Entry> items,long total,int page,int size,List<String> actions) {}

    void insert(AuditEvent event){
        jdbc.update("INSERT INTO audit_log(actor,event_action,animation_id) VALUES (?,?,?)",
            event.actor(),event.action(),event.animationId());
    }

    Page page(String action,int page,int size){
        String where=action.isEmpty()?"":" WHERE event_action=?";
        Object[] filter=action.isEmpty()?new Object[]{}:new Object[]{action};
        long total=jdbc.queryForObject("SELECT COUNT(*) FROM audit_log"+where,Long.class,filter);
        int offset=page*size;
        Object[] args=action.isEmpty()?new Object[]{size,offset}:new Object[]{action,size,offset};
        var items=jdbc.query("SELECT id,actor,event_action,animation_id,created_at FROM audit_log"+where+" ORDER BY id DESC LIMIT ? OFFSET ?",
            (r,n)->new Entry(r.getLong(1),r.getString(2),r.getString(3),r.getLong(4),r.getTimestamp(5).toInstant()),args);
        var actions=jdbc.queryForList("SELECT DISTINCT event_action FROM audit_log ORDER BY event_action",String.class);
        return new Page(items,total,page,size,actions);
    }
}
