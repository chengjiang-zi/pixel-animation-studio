package cn.pixelstudio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/projects/{projectId}/animations")
public class AnimationController {
    private final AnimationService service;
    AnimationController(AnimationService service){this.service=service;}
    record Input(@NotBlank @Size(max=120) String name,@NotNull @Min(0) @Max(4096) Integer frameCount,@NotNull @Min(1) @Max(60) Integer fps){}
    @GetMapping List<AnimationService.Animation> list(Principal user,@PathVariable long projectId){return service.list(user.getName(),projectId);}
    @GetMapping("/page")
    AnimationService.AnimationPage page(Principal user,@PathVariable long projectId,@RequestParam(defaultValue="") String q,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="12") int size) {
        return service.page(user.getName(),projectId,q,page,size);
    }
    @GetMapping("/{id}") AnimationService.Animation get(Principal user,@PathVariable long projectId,@PathVariable long id){return service.get(user.getName(),projectId,id);}
    @PostMapping @ResponseStatus(HttpStatus.CREATED) AnimationService.Animation create(Principal user,@PathVariable long projectId,@Valid @RequestBody Input input){return service.create(user.getName(),projectId,input.name(),input.frameCount(),input.fps());}
    @PutMapping("/{id}") AnimationService.Animation update(Principal user,@PathVariable long projectId,@PathVariable long id,@Valid @RequestBody Input input){return service.update(user.getName(),projectId,id,input.name(),input.frameCount(),input.fps());}
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(Principal user,@PathVariable long projectId,@PathVariable long id){service.delete(user.getName(),projectId,id);}
}
