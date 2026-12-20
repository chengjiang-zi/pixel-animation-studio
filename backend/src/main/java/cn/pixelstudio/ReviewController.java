package cn.pixelstudio;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.util.List;

@RestController
class ReviewController {
    private final ReviewService service;
    ReviewController(ReviewService service){this.service=service;}
    record Submission(@NotNull @Positive Long reviewerId){}
    record Decision(@NotNull Boolean approved,@NotNull @Size(max=500) String note){}
    @GetMapping("/api/projects/reviewers") List<ReviewService.Reviewer> reviewers(Principal user){return service.reviewers(user.getName());}
    @PostMapping("/api/projects/{projectId}/animations/{id}/submit") AnimationService.Animation submit(Principal user,@PathVariable long projectId,@PathVariable long id,@Valid @RequestBody Submission input){return service.submit(user.getName(),projectId,id,input.reviewerId());}
    @PostMapping("/api/projects/{projectId}/animations/{id}/revision") @ResponseStatus(HttpStatus.CREATED) AnimationService.Animation revise(Principal user,@PathVariable long projectId,@PathVariable long id){return service.revise(user.getName(),projectId,id);}
    @GetMapping("/api/reviews") List<ReviewService.Review> queue(Principal user,
        @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size,
        @RequestParam(defaultValue="") String status) {
        return service.queue(user.getName(), page, size, status);
    }
    @PostMapping("/api/reviews/{id}/decision") @ResponseStatus(HttpStatus.NO_CONTENT) void decide(Principal user,@PathVariable long id,@Valid @RequestBody Decision input){service.decide(user.getName(),id,input.approved(),input.note());}
}
