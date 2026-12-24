package cn.pixelstudio;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;

@Component
class GenerationRecovery implements ApplicationRunner {
    private final RecoveryRepository jobs;

    GenerationRecovery(RecoveryRepository jobs) {
        this.jobs = jobs;
    }

    public void run(ApplicationArguments args) {
        jobs.failInterruptedJobs();
    }
}
