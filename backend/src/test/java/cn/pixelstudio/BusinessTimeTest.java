package cn.pixelstudio;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import static org.junit.jupiter.api.Assertions.*;

class BusinessTimeTest {
    private static final List<String> TABLES = List.of(
        "users", "roles", "permissions", "user_roles", "role_permissions",
        "projects", "animations", "generation_jobs", "animation_revision_links",
        "animation_assets", "generation_job_assets");
    private final DriverManagerDataSource ds = new DriverManagerDataSource(
        "jdbc:h2:mem:time-" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1","sa","");
    private final JdbcTemplate jdbc = new JdbcTemplate(ds);

    @Test void freshSchemaProvidesDefaultsAndUpdateRules() {
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(ds);
        for (String table : TABLES) {
            assertEquals(2,jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema=CURRENT_SCHEMA AND table_name=? AND is_nullable='NO'
                  AND column_default IS NOT NULL AND (column_name='created_at'
                  OR (column_name='updated_at' AND column_on_update IS NOT NULL))
                """,Integer.class,table),table);
        }
        jdbc.update("INSERT INTO users(username,password_hash) VALUES ('fixture','synthetic')");
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE created_at=updated_at",Integer.class));
        jdbc.update("UPDATE users SET created_at=TIMESTAMP '2001-01-01 00:00:00', updated_at=TIMESTAMP '2002-01-01 00:00:00'");
        jdbc.update("UPDATE users SET enabled=FALSE");
        assertEquals(1,jdbc.queryForObject("""
            SELECT COUNT(*) FROM users WHERE created_at=TIMESTAMP '2001-01-01 00:00:00'
            AND updated_at>TIMESTAMP '2002-01-01 00:00:00'
            """,Integer.class));
    }

    @Test void legacyAndPartiallyMigratedTablesSurviveRepeatedStartup() {
        for (String table : TABLES) {
            jdbc.execute("CREATE TABLE " + table + " (id INT PRIMARY KEY, label VARCHAR(20))");
            jdbc.update("INSERT INTO " + table + " VALUES (1,'legacy')");
        }
        jdbc.execute("ALTER TABLE projects ADD COLUMN created_at TIMESTAMP DEFAULT TIMESTAMP '2001-01-01 00:00:00' NOT NULL");
        jdbc.execute("ALTER TABLE animations ADD COLUMN updated_at TIMESTAMP NULL");
        jdbc.update("UPDATE animations SET updated_at=TIMESTAMP '2002-01-01 00:00:00'");
        jdbc.execute("ALTER TABLE generation_jobs ADD COLUMN updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL");
        var migration = new BusinessTimestampMigration(new TimestampRepository(jdbc));
        migration.run(null);
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM projects WHERE updated_at=TIMESTAMP '2001-01-01 00:00:00'",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM animations WHERE created_at=TIMESTAMP '2002-01-01 00:00:00'",Integer.class));
        for (String table : TABLES) {
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE created_at=updated_at",Integer.class),table);
            jdbc.update("UPDATE " + table + " SET created_at=TIMESTAMP '2001-01-01 00:00:00', updated_at=TIMESTAMP '2002-01-01 00:00:00'");
        }
        migration.run(null);
        for (String table : TABLES) {
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE updated_at=TIMESTAMP '2002-01-01 00:00:00'",Integer.class),table);
            jdbc.update("UPDATE " + table + " SET label='edited'");
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE created_at=TIMESTAMP '2001-01-01 00:00:00' AND updated_at>TIMESTAMP '2002-01-01 00:00:00'",Integer.class),table);
            jdbc.update("INSERT INTO " + table + "(id,label) VALUES (2,'new')");
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE id=2 AND created_at=updated_at",Integer.class),table);
        }
    }
}
