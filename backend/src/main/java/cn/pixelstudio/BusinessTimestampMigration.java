package cn.pixelstudio;

import java.sql.ResultSetMetaData;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(0) // Upgrade before any generation recovery updates use the new column.
class BusinessTimestampMigration implements ApplicationRunner {
    private static final List<String> TABLES = List.of("projects", "animations", "generation_jobs");
    private final JdbcTemplate jdbc;

    BusinessTimestampMigration(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        String engine = jdbc.execute((ConnectionCallback<String>) connection ->
            connection.getMetaData().getDatabaseProductName());
        for (String table : TABLES) {
            int nullable = jdbc.query("SELECT * FROM " + table + " WHERE 1=0", rs -> {
                ResultSetMetaData columns = rs.getMetaData();
                for (int i = 1; i <= columns.getColumnCount(); i++) {
                    if ("updated_at".equalsIgnoreCase(columns.getColumnName(i))) {
                        return columns.isNullable(i);
                    }
                }
                return -1;
            });
            if (nullable == ResultSetMetaData.columnNoNulls) continue;
            if (nullable == -1) jdbc.execute("ALTER TABLE " + table + " ADD COLUMN updated_at TIMESTAMP NULL");
            // Preserve already recorded values if startup was interrupted during a previous upgrade.
            jdbc.update("UPDATE " + table + " SET updated_at=created_at WHERE updated_at IS NULL");
            if ("MySQL".equals(engine)) {
                jdbc.execute("ALTER TABLE " + table + " MODIFY COLUMN updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP");
            } else if ("H2".equals(engine)) {
                jdbc.execute("ALTER TABLE " + table + " ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP");
                jdbc.execute("ALTER TABLE " + table + " ALTER COLUMN updated_at SET NOT NULL");
            } else {
                throw new IllegalStateException("Unsupported database for timestamp migration: " + engine);
            }
        }
    }
}
