package cn.pixelstudio;

import cn.pixelstudio.RbacService.Role;
import cn.pixelstudio.RbacService.Permission;
import cn.pixelstudio.RbacService.UserView;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
class RbacRepository {
    private final JdbcTemplate jdbc;

    RbacRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private List<Long> ids(String sql,long id){return jdbc.queryForList(sql,Long.class,id);}
    List<Role> roles(){
        return jdbc.query("SELECT id,code,name FROM roles ORDER BY id",(r,n)->new Role(r.getLong(1),r.getString(2),r.getString(3),List.of())).stream()
          .map(r->new Role(r.id(),r.code(),r.name(),ids("SELECT permission_id FROM role_permissions WHERE role_id=?",r.id()))).toList();
    }
    List<Permission> permissions(){return jdbc.query("SELECT id,code,name FROM permissions ORDER BY id",(r,n)->new Permission(r.getLong(1),r.getString(2),r.getString(3)));}
    List<UserView> users(){
        return jdbc.query("SELECT id,username,enabled FROM users ORDER BY id",(r,n)->new UserView(r.getLong(1),r.getString(2),r.getBoolean(3),List.of())).stream()
          .map(u->new UserView(u.id(),u.username(),u.enabled(),ids("SELECT role_id FROM user_roles WHERE user_id=?",u.id()))).toList();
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
