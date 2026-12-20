package cn.pixelstudio;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class AccountRepository {
    record LoginRow(long id, String username, String hash, boolean enabled) {}
    private final JdbcTemplate jdbc;

    AccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void ping() {
        jdbc.queryForObject("SELECT 1", Integer.class);
    }

    Optional<LoginRow> find(String username) {
        return jdbc.query("SELECT id,username,password_hash,enabled FROM users WHERE username=?",
            (r,n) -> new LoginRow(r.getLong(1), r.getString(2), r.getString(3), r.getBoolean(4)),
            username).stream().findFirst();
    }

    boolean active(long id, String name) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE id=? AND username=? AND enabled=TRUE",
            Integer.class, id, name) == 1;
    }

    List<String> permissions(long id) {
        return jdbc.queryForList("""
            SELECT DISTINCT p.code FROM permissions p
            JOIN role_permissions rp ON p.id=rp.permission_id
            JOIN user_roles ur ON ur.role_id=rp.role_id WHERE ur.user_id=?
            """, String.class, id);
    }

    List<String> roles(long id) {
        return jdbc.queryForList("""
            SELECT r.code FROM roles r JOIN user_roles ur ON r.id=ur.role_id WHERE ur.user_id=?
            """, String.class, id);
    }

    void insert(String name, String hash, String role) {
        jdbc.update("INSERT INTO users(username,password_hash) VALUES (?,?)", name, hash);
        int assigned = jdbc.update("""
            INSERT INTO user_roles(user_id,role_id)
            SELECT u.id,r.id FROM users u CROSS JOIN roles r WHERE u.username=? AND r.code=?
            """, name, role);
        if (assigned != 1) throw new IllegalStateException("Required role is missing");
    }

    boolean hasAdmin() {
        return jdbc.queryForObject("""
            SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE r.code='ADMIN'
            """, Integer.class) > 0;
    }

    String engine() {
        return jdbc.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName());
    }

    boolean seeded(String version) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM app_seed WHERE version=?", Integer.class, version) > 0;
    }

    boolean hasData() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class) > 0
            || jdbc.queryForObject("SELECT COUNT(*) FROM projects", Integer.class) > 0;
    }

    void markSeeded(String version) {
        jdbc.update("INSERT INTO app_seed(version) VALUES (?)", version);
    }
}
