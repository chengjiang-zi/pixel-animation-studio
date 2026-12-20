package cn.pixelstudio;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import cn.pixelstudio.ProjectService.Project;

@Repository
class ProjectRepository {
    private static final String COLUMNS = "SELECT id,name,description FROM projects";
    private static final String SEARCH = " WHERE owner_id=? AND (LOCATE(LOWER(?),LOWER(name))>0 OR LOCATE(LOWER(?),LOWER(description))>0)";
    private static final RowMapper<Project> MAPPER = (r,n) -> new Project(r.getLong(1),r.getString(2),r.getString(3));
    private final JdbcTemplate jdbc;

    ProjectRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    long ownerId(String username) {
        return jdbc.queryForObject("SELECT id FROM users WHERE username=?",Long.class,username);
    }

    List<Project> list(long ownerId) {
        return jdbc.query(COLUMNS+" WHERE owner_id=? ORDER BY id DESC",MAPPER,ownerId);
    }

    long count(long ownerId,String query) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM projects"+SEARCH,Long.class,ownerId,query,query);
    }

    List<Project> page(long ownerId,String query,int limit,int offset) {
        return jdbc.query(COLUMNS+SEARCH+" ORDER BY id DESC LIMIT ? OFFSET ?",MAPPER,ownerId,query,query,limit,offset);
    }

    long insert(long ownerId,String name,String description) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(c -> {
            var s = c.prepareStatement("INSERT INTO projects(owner_id,name,description) VALUES (?,?,?)",new String[]{"id"});
            s.setLong(1,ownerId);
            s.setString(2,name);
            s.setString(3,description);
            return s;
        },keys);
        return keys.getKey().longValue();
    }

    Optional<Project> find(long ownerId,long id) {
        return jdbc.query(COLUMNS+" WHERE id=? AND owner_id=?",MAPPER,id,ownerId).stream().findFirst();
    }

    boolean update(long ownerId,long id,String name,String description) {
        return jdbc.update("UPDATE projects SET name=?,description=?,updated_at=CURRENT_TIMESTAMP WHERE id=? AND owner_id=?",name,description,id,ownerId)>0;
    }

    boolean delete(long ownerId,long id) {
        return jdbc.update("DELETE FROM projects WHERE id=? AND owner_id=?",id,ownerId)>0;
    }
}
