package cn.pixelstudio;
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
    private final RbacRepository repository;
    private final PasswordEncoder encoder;
    RbacService(RbacRepository repository,PasswordEncoder encoder){this.repository=repository;this.encoder=encoder;}
    public record Role(long id,String code,String name,List<Long> permissionIds){}
    public record Permission(long id,String code,String name){}
    public record UserView(long id,String username,boolean enabled,List<Long> roleIds){}
    public List<Role> roles(){return repository.roles();}
    public List<Permission> permissions(){return repository.permissions();}
    public List<UserView> users(){return repository.users();}
    public record UserPage(List<UserView> items, long total, int page, int size) {}

    @Transactional(readOnly = true)
    public UserPage pageUsers(String query, int page, int size) {
        if (page < 0 || size < 1 || size > 50 || query.length() > 50 || (long)page * size > Integer.MAX_VALUE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page, size or search query");
        String term = query.trim();
        return new UserPage(repository.pageUsers(term, size, page * size),
            repository.countUsers(term), page, size);
    }

    private Role role(long id) {
        return repository.role(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private UserView user(long id) {
        return repository.user(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private void protectAdmin(Role r){if(r.code().equals("ADMIN"))throw new ResponseStatusException(HttpStatus.CONFLICT,"Administrator role is protected");}
    @Transactional public void createRole(String code,String name){
        try {repository.insertRole(code,name);}
        catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Role already exists");}
    }
    @Transactional public void renameRole(long id,String name){protectAdmin(role(id));repository.renameRole(id,name);}
    @Transactional public void deleteRole(long id){
        var r=role(id);protectAdmin(r);
        if(r.code().equals("CREATOR")||r.code().equals("REVIEWER"))throw new ResponseStatusException(HttpStatus.CONFLICT,"Built-in role cannot be deleted");
        if(repository.countRoleAssignments(id)>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Role assigned to users");
        repository.clearPermissions(id);
        repository.deleteRole(id);
    }
    @Transactional public void setPermissions(long id,List<Long> permissionIds){
        protectAdmin(role(id));
        var available=new HashSet<>(permissions().stream().filter(p->!p.code().equals("RBAC_ADMIN")).map(Permission::id).toList());
        var desired=new LinkedHashSet<>(permissionIds);
        if(!available.containsAll(desired))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid or protected permission");
        repository.clearPermissions(id);
        for(long p:desired)repository.addPermission(id,p);
    }
    @Transactional public void setRoles(String actor,long id,List<Long> roleIds){
        var target=user(id);
        if(target.username().equals(actor))throw new ResponseStatusException(HttpStatus.CONFLICT,"Cannot change own role assignment");
        var roles=roles();var allowed=new HashSet<>(roles.stream().map(Role::id).toList());
        var desired=new LinkedHashSet<>(roleIds);
        if(!allowed.containsAll(desired))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown role");
        long admin=roles.stream().filter(r->r.code().equals("ADMIN")).findFirst().orElseThrow().id();
        if(target.roleIds().contains(admin)||desired.contains(admin))throw new ResponseStatusException(HttpStatus.CONFLICT,"Bootstrap administrator assignments are protected");
        repository.clearRoles(id);
        for(long r:desired)repository.addRole(id,r);
    }
    @Transactional public void setEnabled(String actor,long id,boolean enabled){
        var target=user(id);
        if(target.username().equals(actor)||roles().stream().anyMatch(r->r.code().equals("ADMIN")&&target.roleIds().contains(r.id())))throw new ResponseStatusException(HttpStatus.CONFLICT,"Administrator is protected");
        repository.setEnabled(id,enabled);
    }
    private void protectUser(String actor,UserView target){
        if(target.username().equals(actor)||roles().stream().anyMatch(r->r.code().equals("ADMIN")&&target.roleIds().contains(r.id())))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Administrator is protected");
    }
    @Transactional public void createUser(String username,String password){
        try {repository.insertUser(username,encoder.encode(password));}
        catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Username already exists");}
        repository.assignCreator(username);
    }
    @Transactional public void resetPassword(String actor,long id,String password){
        protectUser(actor,user(id));
        repository.updatePassword(id,encoder.encode(password));
    }
    @Transactional public void deleteUser(String actor,long id){
        protectUser(actor,user(id));
        if(repository.countProjects(id)>0
           ||repository.countReviews(id)>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"User owns projects or review records");
        repository.clearRoles(id);
        try {repository.deleteUser(id);}
        catch(DataIntegrityViolationException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"User has dependent data");}
    }
}
