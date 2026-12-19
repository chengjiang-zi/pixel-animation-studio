package cn.pixelstudio;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("grading-demo")
@Order(10)
class GradingDemoAccounts implements ApplicationRunner {
    static final String MARKER = "grading-demo-accounts-v1";
    private static final Map<String, String> ROLES = Map.of(
        "demo_creator", "CREATOR", "demo_reviewer", "REVIEWER", "demo_admin", "ADMIN");
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final Environment env;

    GradingDemoAccounts(JdbcTemplate jdbc, PasswordEncoder encoder, Environment env) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.env = env;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String product = jdbc.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName());
        if (!"H2".equals(product) || !env.getProperty("PIXEL_GRADING_DISPOSABLE", Boolean.class, false))
            throw new IllegalStateException("grading-demo requires H2 and PIXEL_GRADING_DISPOSABLE=true. Use a disposable database only.");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM app_seed WHERE version=?", Integer.class, MARKER) != 0)
            return;
        if (jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class) != 0
                || jdbc.queryForObject("SELECT COUNT(*) FROM projects", Integer.class) != 0)
            throw new IllegalStateException("grading-demo requires an empty unseeded database. Use a new H2 file.");
        Map<String, String> passwords = new LinkedHashMap<>();
        for (var account : ROLES.entrySet()) {
            String key = "PIXEL_GRADING_" + account.getValue() + "_PASSWORD";
            String password = env.getProperty(key, "");
            if (!password.matches("(?=.*[A-Za-z])(?=.*[0-9])[!-~]{12,60}") || passwords.containsValue(password))
                throw new IllegalStateException(key + " must be a distinct 12–60-character local password containing letters and digits.");
            passwords.put(account.getKey(), password);
        }
        for (var account : ROLES.entrySet()) {
            jdbc.update("INSERT INTO users(username,password_hash) VALUES (?,?)",
                account.getKey(), encoder.encode(passwords.get(account.getKey())));
            int assigned = jdbc.update("""
                INSERT INTO user_roles(user_id,role_id)
                SELECT u.id,r.id FROM users u CROSS JOIN roles r WHERE u.username=? AND r.code=?
                """, account.getKey(), account.getValue());
            if (assigned != 1) throw new IllegalStateException("Missing grading-demo role: " + account.getValue());
        }
        jdbc.update("INSERT INTO app_seed(version) VALUES (?)", MARKER);
    }
}
