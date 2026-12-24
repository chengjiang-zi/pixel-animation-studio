package cn.pixelstudio;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(0)
class BusinessTimestampMigration implements ApplicationRunner {
    private final TimestampRepository timestamps;

    BusinessTimestampMigration(TimestampRepository timestamps) {
        this.timestamps = timestamps;
    }

    @Override
    public void run(ApplicationArguments args) {
        timestamps.upgrade();
    }
}
