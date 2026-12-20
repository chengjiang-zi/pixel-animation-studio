package cn.pixelstudio;

import java.security.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects/{project}/animations/{id}/timing")
class TimingController {
    private final TimingService timing;
    TimingController(TimingService timing) { this.timing = timing; }

    @GetMapping
    TimingService.Analysis analyze(Principal user, @PathVariable long project, @PathVariable long id) {
        return timing.inspect(user.getName(), project, id);
    }

    @PostMapping("/advice")
    TimingService.Advice advise(Principal user, @PathVariable long project, @PathVariable long id) {
        return timing.advise(user.getName(), project, id);
    }
}
