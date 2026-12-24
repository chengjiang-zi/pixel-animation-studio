package cn.pixelstudio;

import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class TimestampRepository {
    private static final List<String> TABLES = List.of(
        "users", "roles", "permissions", "user_roles", "role_permissions",
        "projects", "animations", "generation_jobs", "animation_revision_links",
        "animation_assets", "generation_job_assets");
    private final JdbcTemplate jdbc;

    TimestampRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void upgrade() {
        String engine = jdbc.execute((ConnectionCallback<String>) connection ->
            connection.getMetaData().getDatabaseProductName());
        boolean h2 = "H2".equals(engine);
        if (!h2 && !"MySQL".equals(engine)) {
            throw new IllegalStateException("Unsupported database for timestamp migration: " + engine);
        }
        String metadata = "SELECT column_name, is_nullable, column_default, "
            + (h2 ? "column_on_update" : "extra")
            + " FROM information_schema.columns WHERE table_schema = "
            + (h2 ? "CURRENT_SCHEMA" : "DATABASE()")
            + " AND LOWER(table_name)=? AND LOWER(column_name) IN ('created_at','updated_at')";
        for (String table : TABLES) {
            var columns = jdbc.query(metadata, (rs, row) -> new Column(
                rs.getString(1).toLowerCase(Locale.ROOT), "YES".equals(rs.getString(2)),
                rs.getString(3), rs.getString(4)), table);
            for (String name : List.of("created_at", "updated_at")) {
                if (columns.stream().noneMatch(c -> c.name().equals(name))) {
                    jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + name + " TIMESTAMP NULL");
                }
            }
            // One statement preserves either recorded value even after an interrupted upgrade.
            if (columns.size() < 2 || columns.stream().anyMatch(Column::nullable)) {
                jdbc.update("UPDATE " + table + " SET created_at=COALESCE(created_at,updated_at,CURRENT_TIMESTAMP), "
                    + "updated_at=COALESCE(updated_at,created_at,CURRENT_TIMESTAMP) "
                    + "WHERE created_at IS NULL OR updated_at IS NULL");
            }
            for (String name : List.of("created_at", "updated_at")) {
                boolean updated = name.equals("updated_at");
                if (columns.stream().anyMatch(c -> c.name().equals(name) && c.ready(updated, h2))) continue;
                String alter = "ALTER TABLE " + table;
                if (h2) {
                    String column = alter + " ALTER COLUMN " + name;
                    jdbc.execute(column + " SET DEFAULT CURRENT_TIMESTAMP");
                    jdbc.execute(column + " SET NOT NULL");
                    if (updated) jdbc.execute(column + " SET ON UPDATE CURRENT_TIMESTAMP");
                } else {
                    jdbc.execute(alter + " MODIFY COLUMN " + name + " TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP"
                        + (updated ? " ON UPDATE CURRENT_TIMESTAMP" : ""));
                }
            }
        }
    }

    private record Column(String name, boolean nullable, String defaultValue, String updateRule) {
        boolean ready(boolean updated, boolean h2) {
            return !nullable && defaultValue != null && defaultValue.toUpperCase(Locale.ROOT).startsWith("CURRENT_TIMESTAMP")
                && (!updated || (updateRule != null && updateRule.toUpperCase(Locale.ROOT)
                    .contains(h2 ? "CURRENT_TIMESTAMP" : "ON UPDATE CURRENT_TIMESTAMP")));
        }
    }
}
