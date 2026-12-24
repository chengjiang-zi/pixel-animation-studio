package cn.pixelstudio;

import cn.pixelstudio.review.ReviewWorkflow;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

class ReviewRaceTest {
    @EnableTransactionManagement
    static class Transactions {}

    private final DriverManagerDataSource ds = new DriverManagerDataSource(
        "jdbc:h2:mem:review-" + UUID.randomUUID() + ";MODE=MySQL;LOCK_TIMEOUT=5000");
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private Connection keepAlive;

    @BeforeEach void prepare() throws SQLException {
        // 每个事务独占连接，最后关闭保活连接时销毁本次测试的内存库。
        keepAlive = ds.getConnection();
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(ds);
        jdbc.update("INSERT INTO users(id,username,password_hash) VALUES (1,'创作者',''),(2,'审核员','')");
        jdbc.update("INSERT INTO projects(id,owner_id,name) VALUES (10,1,'测试项目')");
        jdbc.update("INSERT INTO animations(id,project_id,name,status,reviewer_id) VALUES (42,10,'走路','IN_REVIEW',2)");
    }

    @AfterEach void close() throws SQLException {
        try {
            context.close();
        } finally {
            if (keepAlive != null) keepAlive.close();
        }
    }

    private ReviewService service(ReviewRepository repository) {
        context.registerBean(JdbcTemplate.class, () -> jdbc);
        context.registerBean(JdbcTransactionManager.class, () -> new JdbcTransactionManager(ds));
        context.registerBean(ReviewRepository.class, () -> repository);
        context.register(Transactions.class, ReviewAdapters.class, ReviewService.class,
            AuditService.class, AuditRepository.class, AnimationService.class, AnimationRepository.class,
            ProjectService.class, ProjectRepository.class);
        context.refresh();
        return context.getBean(ReviewService.class);
    }

    @Test void oppositeDecisionsCommitExactlyOneMatchingAuditEntry() throws Exception {
        var bothRead = new CountDownLatch(2);
        var reviews = service(new ReviewRepository(jdbc) {
            @Override public String assignedStatus(String reviewer, long id) {
                String status = super.assignedStatus(reviewer, id);
                assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
                assertEquals("IN_REVIEW", status);
                // 两个事务都读到待审后才允许继续，确保实际竞争发生在条件更新处。
                bothRead.countDown();
                try {
                    assertTrue(bothRead.await(5, SECONDS), "另一事务未及时读到待审记录");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError("等待并发审批时被中断", e);
                }
                return status;
            }
        });

        var pool = Executors.newFixedThreadPool(2);
        try {
            var approve = pool.submit(() -> decide(reviews, true, "动作流畅"));
            var reject = pool.submit(() -> decide(reviews, false, "请调整帧间隔"));
            boolean approved = approve.get(15, SECONDS);
            assertNotEquals(approved, reject.get(15, SECONDS), "两次审批应恰有一次成功");

            var animation = new AnimationRepository(jdbc).find(10, 42).orElseThrow();
            assertEquals(approved ? "APPROVED" : "REJECTED", animation.status());
            assertEquals(approved ? "动作流畅" : "请调整帧间隔", animation.reviewNote());
            var audit = jdbc.queryForObject("SELECT actor,event_action,animation_id FROM audit_log",
                (r,n) -> new AuditEvent(r.getString(1), r.getString(2), r.getLong(3)));
            assertEquals(new AuditEvent("审核员", approved ? "APPROVE" : "REJECT", 42), audit);
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, SECONDS), "审批线程未及时退出");
        }
    }

    private boolean decide(ReviewService reviews, boolean approve, String note) {
        try {
            reviews.decide("审核员", 42, approve, note);
            return true;
        } catch (ReviewWorkflow.Refused e) {
            assertEquals(ReviewWorkflow.Failure.CONFLICT, e.reason);
            return false;
        }
    }

    @Test void auditInsertFailureRollsBackDecisionAndNote() {
        var reviews = service(new ReviewRepository(jdbc));
        jdbc.execute("ALTER TABLE audit_log ADD CONSTRAINT block_approval CHECK (event_action <> 'APPROVE')");
        assertThrows(DataIntegrityViolationException.class, () -> reviews.decide("审核员", 42, true, "动作流畅"));

        var animation = new AnimationRepository(jdbc).find(10, 42).orElseThrow();
        assertEquals("IN_REVIEW", animation.status());
        assertNull(animation.reviewNote());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM audit_log", Integer.class));
    }
}
