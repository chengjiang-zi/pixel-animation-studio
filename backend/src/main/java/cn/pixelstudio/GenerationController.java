package cn.pixelstudio;
import java.security.Principal;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
@RestController
@RequestMapping("/api/projects/{project}/animations/{animation}/jobs")
class GenerationController {
    private final GenerationService service;
    GenerationController(GenerationService service){this.service=service;}
    record Input(@NotNull @Min(2) @Max(64) Integer step){}
    @GetMapping List<GenerationService.Job> list(Principal user,@PathVariable long project,@PathVariable long animation){return service.list(user.getName(),project,animation);}
    @PostMapping @ResponseStatus(HttpStatus.CREATED) GenerationService.Job create(Principal user,@PathVariable long project,@PathVariable long animation,@Valid @RequestBody Input input){return service.enqueue(user.getName(),project,animation,input.step());}
    @PostMapping("/{job}/run") GenerationService.Job run(Principal user,@PathVariable long project,@PathVariable long animation,@PathVariable long job){return service.run(user.getName(),project,animation,job);}
    @PostMapping("/{job}/cancel") GenerationService.Job cancel(Principal user,@PathVariable long project,@PathVariable long animation,@PathVariable long job){return service.cancel(user.getName(),project,animation,job);}
    @PostMapping("/{job}/retry") GenerationService.Job retry(Principal user,@PathVariable long project,@PathVariable long animation,@PathVariable long job){return service.retry(user.getName(),project,animation,job);}
    @GetMapping(value="/{job}/source.png",produces=MediaType.IMAGE_PNG_VALUE) byte[] source(Principal user,@PathVariable long project,@PathVariable long animation,@PathVariable long job){return service.source(user.getName(),project,animation,job);}
    @GetMapping(value="/{job}/result.png",produces=MediaType.IMAGE_PNG_VALUE) byte[] result(Principal user,@PathVariable long project,@PathVariable long animation,@PathVariable long job){return service.result(user.getName(),project,animation,job);}
    @PostMapping("/{job}/apply") @ResponseStatus(HttpStatus.NO_CONTENT) void apply(Principal user,@PathVariable long project,@PathVariable long animation,@PathVariable long job){service.apply(user.getName(),project,animation,job);}
}
