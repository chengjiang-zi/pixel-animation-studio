package cn.pixelstudio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {
    private final ProjectService service;
    ProjectController(ProjectService service) { this.service=service; }
    record Input(@NotBlank @Size(max=120) String name,@NotNull @Size(max=500) String description) {}
    @GetMapping List<ProjectService.Project> list(Principal user) { return service.list(user.getName()); }
    @GetMapping("/page")
    ProjectService.ProjectPage page(Principal user,@RequestParam(defaultValue="") String q,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="12") int size) {
        return service.page(user.getName(),q,page,size);
    }
    @GetMapping("/{id}") ProjectService.Project get(Principal user,@PathVariable long id) { return service.get(user.getName(),id); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) ProjectService.Project create(Principal user,@Valid @RequestBody Input input) { return service.create(user.getName(),input.name(),input.description()); }
    @PutMapping("/{id}") ProjectService.Project update(Principal user,@PathVariable long id,@Valid @RequestBody Input input) { return service.update(user.getName(),id,input.name(),input.description()); }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(Principal user,@PathVariable long id) { service.delete(user.getName(),id); }
}
