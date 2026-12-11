package cn.pixelstudio;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class DatabaseSeedTest {
    @Test void seedingTwicePreservesCustomizedPermissionsAndNames() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:seed-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1","sa","");
        var seed = new ResourceDatabasePopulator(new ClassPathResource("schema.sql"),new ClassPathResource("data.sql"));
        var jdbc = new JdbcTemplate(ds);
        seed.execute(ds);
        assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM roles",Integer.class));
        assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM permissions",Integer.class));
        assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM role_permissions",Integer.class));
        jdbc.update("UPDATE roles SET name='自定义创作者' WHERE code='CREATOR'");
        jdbc.update("DELETE FROM role_permissions WHERE role_id=(SELECT id FROM roles WHERE code='CREATOR')");
        jdbc.update("DELETE FROM role_permissions WHERE role_id=(SELECT id FROM roles WHERE code='REVIEWER')");
        seed.execute(ds);
        assertEquals("自定义创作者",jdbc.queryForObject("SELECT name FROM roles WHERE code='CREATOR'",String.class));
        assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM roles",Integer.class));
        assertEquals(4,jdbc.queryForObject("SELECT COUNT(*) FROM permissions",Integer.class));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM app_seed",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM role_permissions",Integer.class));
        assertEquals("ADMIN",jdbc.queryForObject("SELECT r.code FROM roles r JOIN role_permissions rp ON r.id=rp.role_id",String.class));
    }
}
