package cn.pixelstudio;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@Service
public class RbacService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    RbacService(JdbcTemplate jdbc,PasswordEncoder encoder){this.jdbc=jdbc;this.encoder=encoder;}
    public record Role(long id,String code,String name,List<Long> permissionIds){}
    public record Permission(long id,String code,String name){}
    public record UserView(long id,String username,boolean enabled,List<Long> roleIds){}
    private List<Long> ids(String sql,long id){return jdbc.queryForList(sql,Long.class,id);}
    public List<Role> roles(){
        return jdbc.query("SELECT id,code,name FROM roles ORDER BY id",(r,n)->new Role(r.getLong(1),r.getString(2),r.getString(3),List.of())).stream()
          .map(r->new Role(r.id(),r.code(),r.name(),ids("SELECT permission_id FROM role_permissions WHERE role_id=?",r.id()))).toList();
    }
    public List<Permission> permissions(){return jdbc.query("SELECT id,code,name FROM permissions ORDER BY id",(r,n)->new Permission(r.getLong(1),r.getString(2),r.getString(3)));}
    public List<UserView> users(){
        return jdbc.query("SELECT id,username,enabled FROM users ORDER BY id",(r,n)->new UserView(r.getLong(1),r.getString(2),r.getBoolean(3),List.of())).stream()
          .map(u->new UserView(u.id(),u.username(),u.enabled(),ids("SELECT role_id FROM user_roles WHERE user_id=?",u.id()))).toList();
    }
    private Role role(long id){return roles().stream().filter(r->r.id()==id).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));}
    private UserView user(long id){return users().stream().filter(u->u.id()==id).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));}
    private void protectAdmin(Role r){if(r.code().equals("ADMIN"))throw new ResponseStatusException(HttpStatus.CONFLICT,"Administrator role is protected");}
    @Transactional public void createRole(String code,String name){
        try {jdbc.update("INSERT INTO roles(code,name) VALUES (?,?)",code,name);}
        catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Role already exists");}
    }
    @Transactional public void renameRole(long id,String name){protectAdmin(role(id));jdbc.update("UPDATE roles SET name=? WHERE id=?",name,id);}
    @Transactional public void deleteRole(long id){
        var r=role(id);protectAdmin(r);
        if(r.code().equals("CREATOR")||r.code().equals("REVIEWER"))throw new ResponseStatusException(HttpStatus.CONFLICT,"Built-in role cannot be deleted");
        if(jdbc.queryForObject("SELECT COUNT(*) FROM user_roles WHERE role_id=?",Integer.class,id)>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Role assigned to users");
        jdbc.update("DELETE FROM role_permissions WHERE role_id=?",id);
        jdbc.update("DELETE FROM roles WHERE id=?",id);
    }
    @Transactional public void setPermissions(long id,List<Long> permissionIds){
        protectAdmin(role(id));
        var available=new HashSet<>(permissions().stream().filter(p->!p.code().equals("RBAC_ADMIN")).map(Permission::id).toList());
        var desired=new LinkedHashSet<>(permissionIds);
        if(!available.containsAll(desired))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid or protected permission");
        jdbc.update("DELETE FROM role_permissions WHERE role_id=?",id);
        for(long p:desired)jdbc.update("INSERT INTO role_permissions(role_id,permission_id) VALUES (?,?)",id,p);
    }
    @Transactional public void setRoles(String actor,long id,List<Long> roleIds){
        var target=user(id);
        if(target.username().equals(actor))throw new ResponseStatusException(HttpStatus.CONFLICT,"Cannot change own role assignment");
        var roles=roles();var allowed=new HashSet<>(roles.stream().map(Role::id).toList());
        var desired=new LinkedHashSet<>(roleIds);
        if(!allowed.containsAll(desired))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown role");
        long admin=roles.stream().filter(r->r.code().equals("ADMIN")).findFirst().orElseThrow().id();
        if(target.roleIds().contains(admin)||desired.contains(admin))throw new ResponseStatusException(HttpStatus.CONFLICT,"Bootstrap administrator assignments are protected");
        jdbc.update("DELETE FROM user_roles WHERE user_id=?",id);
        for(long r:desired)jdbc.update("INSERT INTO user_roles(user_id,role_id) VALUES (?,?)",id,r);
    }
    @Transactional public void setEnabled(String actor,long id,boolean enabled){
        var target=user(id);
        if(target.username().equals(actor)||roles().stream().anyMatch(r->r.code().equals("ADMIN")&&target.roleIds().contains(r.id())))throw new ResponseStatusException(HttpStatus.CONFLICT,"Administrator is protected");
        jdbc.update("UPDATE users SET enabled=? WHERE id=?",enabled,id);
    }
    private void protectUser(String actor,UserView target){
        if(target.username().equals(actor)||roles().stream().anyMatch(r->r.code().equals("ADMIN")&&target.roleIds().contains(r.id())))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Administrator is protected");
    }
    @Transactional public void createUser(String username,String password){
        try {jdbc.update("INSERT INTO users(username,password_hash) VALUES (?,?)",username,encoder.encode(password));}
        catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Username already exists");}
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT u.id,r.id FROM users u CROSS JOIN roles r WHERE u.username=? AND r.code='CREATOR'",username);
    }
    @Transactional public void resetPassword(String actor,long id,String password){
        protectUser(actor,user(id));
        jdbc.update("UPDATE users SET password_hash=? WHERE id=?",encoder.encode(password),id);
    }
    @Transactional public void deleteUser(String actor,long id){
        protectUser(actor,user(id));
        if(jdbc.queryForObject("SELECT COUNT(*) FROM projects WHERE owner_id=?",Integer.class,id)>0
           ||jdbc.queryForObject("SELECT COUNT(*) FROM animations WHERE reviewer_id=?",Integer.class,id)>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"User owns projects or review records");
        jdbc.update("DELETE FROM user_roles WHERE user_id=?",id);
        try {jdbc.update("DELETE FROM users WHERE id=?",id);}
        catch(DataIntegrityViolationException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"User has dependent data");}
    }
}
