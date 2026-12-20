package cn.pixelstudio;

import cn.pixelstudio.RbacService.Role;
import cn.pixelstudio.RbacService.Permission;
import cn.pixelstudio.RbacService.UserView;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Repository;

@Repository
class RbacRepository {
    private final JdbcTemplate jdbc;

    RbacRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    // Read each relationship in one query. LEFT JOIN retains roles without permissions.
    private static final String ROLE_SQL = """
        SELECT r.id, r.code, r.name, rp.permission_id
        FROM roles r LEFT JOIN role_permissions rp ON rp.role_id = r.id
        """;
    private static final ResultSetExtractor<List<Role>> ROLES = rows -> {
        var byId = new LinkedHashMap<Long, Role>();
        while (rows.next()) {
            long id = rows.getLong("id");
            if (!byId.containsKey(id)) {
                byId.put(id, new Role(id, rows.getString("code"), rows.getString("name"), new ArrayList<>()));
            }
            Long permission = rows.getObject("permission_id", Long.class);
            if (permission != null) byId.get(id).permissionIds().add(permission);
        }
        return List.copyOf(byId.values());
    };

    List<Role> roles() {
        return jdbc.query(ROLE_SQL + " ORDER BY r.id, rp.permission_id", ROLES);
    }

    Optional<Role> role(long id) {
        return jdbc.query(ROLE_SQL + " WHERE r.id=? ORDER BY rp.permission_id", ROLES, id)
            .stream().findFirst();
    }

    List<Permission> permissions() {
        return jdbc.query("SELECT id,code,name FROM permissions ORDER BY id",
            (r,n) -> new Permission(r.getLong(1), r.getString(2), r.getString(3)));
    }

    private static final String USER_COLUMNS = "SELECT u.id, u.username, u.enabled, ur.role_id FROM ";
    private static final String USER_ROLES = " u LEFT JOIN user_roles ur ON ur.user_id=u.id ";
    private static final String USER_SEARCH = " WHERE LOCATE(LOWER(?), LOWER(username)) > 0 ";
    private static final ResultSetExtractor<List<UserView>> USERS = rows -> {
        var byId = new LinkedHashMap<Long, UserView>();
        while (rows.next()) {
            long id = rows.getLong("id");
            if (!byId.containsKey(id)) {
                byId.put(id, new UserView(id, rows.getString("username"), rows.getBoolean("enabled"),
                    new ArrayList<>()));
            }
            Long role = rows.getObject("role_id", Long.class);
            if (role != null) byId.get(id).roleIds().add(role);
        }
        return List.copyOf(byId.values());
    };

    List<UserView> users() {
        return jdbc.query(USER_COLUMNS + "users" + USER_ROLES + "ORDER BY u.id, ur.role_id", USERS);
    }

    Optional<UserView> user(long id) {
        return jdbc.query(USER_COLUMNS + "users" + USER_ROLES + "WHERE u.id=? ORDER BY ur.role_id",
            USERS, id).stream().findFirst();
    }

    long countUsers(String query) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM users" + USER_SEARCH, Long.class, query);
    }

    List<UserView> pageUsers(String query, int size, int offset) {
        // Page accounts before joining. Otherwise an account with many roles can span two pages.
        String page = "(SELECT id, username, enabled FROM users" + USER_SEARCH
            + "ORDER BY id DESC LIMIT ? OFFSET ?)";
        return jdbc.query(USER_COLUMNS + page + USER_ROLES + "ORDER BY u.id DESC, ur.role_id",
            USERS, query, size, offset);
    }

    void insertRole(String code,String name) {
        jdbc.update("INSERT INTO roles(code,name) VALUES (?,?)",code,name);
    }

    void renameRole(long id,String name) {
        jdbc.update("UPDATE roles SET name=? WHERE id=?",name,id);
    }

    int countRoleAssignments(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM user_roles WHERE role_id=?",Integer.class,id);
    }

    void clearPermissions(long id) {
        jdbc.update("DELETE FROM role_permissions WHERE role_id=?",id);
    }

    void deleteRole(long id) {
        jdbc.update("DELETE FROM roles WHERE id=?",id);
    }

    void addPermission(long id,long permissionId) {
        jdbc.update("INSERT INTO role_permissions(role_id,permission_id) VALUES (?,?)",id,permissionId);
    }

    void clearRoles(long id) {
        jdbc.update("DELETE FROM user_roles WHERE user_id=?",id);
    }

    void addRole(long id,long roleId) {
        jdbc.update("INSERT INTO user_roles(user_id,role_id) VALUES (?,?)",id,roleId);
    }

    void setEnabled(long id,boolean enabled) {
        jdbc.update("UPDATE users SET enabled=? WHERE id=?",enabled,id);
    }

    void insertUser(String username,String hash) {
        jdbc.update("INSERT INTO users(username,password_hash) VALUES (?,?)",username,hash);
    }

    void assignCreator(String username) {
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT u.id,r.id FROM users u CROSS JOIN roles r WHERE u.username=? AND r.code='CREATOR'",username);
    }

    void updatePassword(long id,String hash) {
        jdbc.update("UPDATE users SET password_hash=? WHERE id=?",hash,id);
    }

    int countProjects(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM projects WHERE owner_id=?",Integer.class,id);
    }

    int countReviews(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM animations WHERE reviewer_id=?",Integer.class,id);
    }

    void deleteUser(long id) {
        jdbc.update("DELETE FROM users WHERE id=?",id);
    }
}
