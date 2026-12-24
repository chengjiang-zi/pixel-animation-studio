package cn.pixelstudio;

import cn.pixelstudio.review.ReviewWorkflow;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ReviewAdapters {
    @Bean
    ReviewWorkflow reviewWorkflow(ReviewWorkflow.Store store, AnimationService animations,
                                  ApplicationEventPublisher events) {
        return new ReviewWorkflow(store, (owner, project, id) -> {
            var a = animations.get(owner, project, id);
            return new ReviewWorkflow.Version(a.name(), a.status(), a.revision(), a.frameCount(), a.fps());
        }, (actor, action, id) -> {
            events.publishEvent(new AuditEvent(actor, action.name(), id));
            var topic = action == ReviewWorkflow.Action.SUBMIT ? LiveHub.Change.REVIEW : LiveHub.Change.ANIMATION;
            events.publishEvent(new LiveHub.Changed(id, topic));
        });
    }
}
