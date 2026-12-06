package cn.pixelstudio;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.List;

@Service
public class ProjectService {
    private final JdbcTemplate jdbc;
    ProjectService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public record Project(long id,String name,String description) {}
    private Long owner(String username) { return jdbc.queryForObject("SELECT id FROM users WHERE username=?",Long.class,username); }
    public List<Project> list(String username) { return jdbc.query("SELECT id,name,description FROM projects WHERE owner_id=? ORDER BY id DESC",(r,n)->new Project(r.getLong(1),r.getString(2),r.getString(3)),owner(username)); }
    @org.springframework.transaction.annotation.Transactional
    public Project create(String username,String name,String description) {
        long id=owner(username);
        var keys=new GeneratedKeyHolder();
        jdbc.update(c->{var s=c.prepareStatement("INSERT INTO projects(owner_id,name,description) VALUES (?,?,?)",new String[]{"id"});s.setLong(1,id);s.setString(2,name);s.setString(3,description);return s;},keys);
        return new Project(keys.getKey().longValue(),name,description);
    }
    public Project get(String username,long id) {
        return jdbc.query("SELECT id,name,description FROM projects WHERE id=? AND owner_id=?",(r,n)->new Project(r.getLong(1),r.getString(2),r.getString(3)),id,owner(username)).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    public Project update(String username,long id,String name,String description) {
        if(jdbc.update("UPDATE projects SET name=?,description=? WHERE id=? AND owner_id=?",name,description,id,owner(username))==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return new Project(id,name,description);
    }
    public void delete(String username,long id) {
        try {
            if(jdbc.update("DELETE FROM projects WHERE id=? AND owner_id=?",id,owner(username))==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        } catch(DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Delete animations before deleting the project");
        }
    }
}
