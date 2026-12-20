package cn.pixelstudio;

import cn.pixelstudio.review.ReviewWorkflow;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
public class ReviewService {
    private final ReviewRepository repository;
    private final AnimationService animations;
    private final ReviewWorkflow workflow;
    ReviewService(ReviewRepository repository,AnimationService animations,ReviewWorkflow workflow){
        this.repository=repository;this.animations=animations;this.workflow=workflow;
    }
    public record Reviewer(long id,String username){}
    public record Review(long id,String projectName,String name,int revision,int frameCount,int fps,String status,String reviewNote){}
    public List<Reviewer> reviewers(String owner){
        return repository.reviewers(owner);
    }
    @Transactional public AnimationService.Animation submit(String owner,long project,long id,long reviewer){
        workflow.submit(owner, project, id, reviewer);
        return animations.get(owner,project,id);
    }
    public List<Review> queue(String reviewer, int page, int size, String status) {
        if (page < 0 || size < 1 || size > 100 || !List.of("", "IN_REVIEW", "APPROVED", "REJECTED").contains(status))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid review filter");
        return repository.queue(reviewer, (long) page * size, size, status);
    }
    @Transactional public void decide(String reviewer,long id,boolean approve,String note){
        workflow.decide(reviewer, id, approve, note);
    }

    @Transactional
    public AnimationService.Animation revise(String owner, long project, long id) {
        long next = workflow.revise(owner, project, id);
        return animations.get(owner, project, next);
    }
}
