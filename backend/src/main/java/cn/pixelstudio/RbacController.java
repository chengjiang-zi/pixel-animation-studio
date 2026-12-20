package cn.pixelstudio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
class RbacController {
    private final RbacService service;
    RbacController(RbacService service){this.service=service;}
    record RoleInput(@NotBlank @Pattern(regexp="[A-Z][A-Z0-9_]{1,49}") String code,@NotBlank @Size(max=100) String name){}
    record NameInput(@NotBlank @Size(max=100) String name){}
    record Ids(@NotNull @Size(max=100) List<@NotNull @Positive Long> ids){}
    record Enabled(@NotNull Boolean enabled){}
    record Password(@NotBlank @Size(min=6,max=60) @Pattern(regexp="(?=.*[A-Za-z])(?=.*[0-9])[!-~]+") String password){}
    record NewUser(@NotBlank @Pattern(regexp="[A-Za-z0-9_]{3,50}") String username,@NotBlank @Size(min=6,max=60) @Pattern(regexp="(?=.*[A-Za-z])(?=.*[0-9])[!-~]+") String password){}
    @GetMapping("/roles") List<RbacService.Role> roles(){return service.roles();}
    @GetMapping("/permissions") List<RbacService.Permission> permissions(){return service.permissions();}
    @GetMapping("/users") List<RbacService.UserView> users(){return service.users();}
    @GetMapping("/users/page")
    RbacService.UserPage pageUsers(@RequestParam(defaultValue="") String q,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="10") int size) {
        return service.pageUsers(q, page, size);
    }
    @PostMapping("/roles") @ResponseStatus(HttpStatus.CREATED) void create(@Valid @RequestBody RoleInput r){service.createRole(r.code(),r.name());}
    @PutMapping("/roles/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void rename(@PathVariable long id,@Valid @RequestBody NameInput r){service.renameRole(id,r.name());}
    @DeleteMapping("/roles/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(@PathVariable long id){service.deleteRole(id);}
    @PutMapping("/roles/{id}/permissions") @ResponseStatus(HttpStatus.NO_CONTENT) void permissions(@PathVariable long id,@Valid @RequestBody Ids r){service.setPermissions(id,r.ids());}
    @PutMapping("/users/{id}/roles") @ResponseStatus(HttpStatus.NO_CONTENT) void roles(Principal actor,@PathVariable long id,@Valid @RequestBody Ids r){service.setRoles(actor.getName(),id,r.ids());}
    @PutMapping("/users/{id}/enabled") @ResponseStatus(HttpStatus.NO_CONTENT) void enabled(Principal actor,@PathVariable long id,@Valid @RequestBody Enabled r){service.setEnabled(actor.getName(),id,r.enabled());}
    @PostMapping("/users") @ResponseStatus(HttpStatus.CREATED) void createUser(@Valid @RequestBody NewUser r){service.createUser(r.username(),r.password());}
    @PutMapping("/users/{id}/password") @ResponseStatus(HttpStatus.NO_CONTENT) void password(Principal actor,@PathVariable long id,@Valid @RequestBody Password r){service.resetPassword(actor.getName(),id,r.password());}
    @DeleteMapping("/users/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void deleteUser(Principal actor,@PathVariable long id){service.deleteUser(actor.getName(),id);}
}
