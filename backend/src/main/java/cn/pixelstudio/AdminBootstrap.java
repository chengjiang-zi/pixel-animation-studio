package cn.pixelstudio;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@org.springframework.context.annotation.Profile("!grading-demo")
class AdminBootstrap implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final String username,password;
    AdminBootstrap(JdbcTemplate jdbc, PasswordEncoder encoder,
       @Value("${PIXEL_ADMIN_USERNAME:}") String username,@Value("${PIXEL_ADMIN_PASSWORD:}") String password) {
       this.jdbc=jdbc;this.encoder=encoder;this.username=username;this.password=password;
    }
    @Override @Transactional public void run(ApplicationArguments args) {
       if(username.isBlank() && password.isBlank()) return;
       if(!username.matches("[A-Za-z0-9_]{3,50}") || !password.matches("(?=.*[A-Za-z])(?=.*[0-9])[!-~]{12,60}"))
           throw new IllegalStateException("Configure a valid bootstrap administrator username and a strong password");
       if(jdbc.queryForObject("SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE r.code='ADMIN'",Integer.class)>0) return;
       if(jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE username=?",Integer.class,username)>0)
           throw new IllegalStateException("Bootstrap must use a new, unused administrator username");
       jdbc.update("INSERT INTO users(username,password_hash) VALUES (?,?)",username,encoder.encode(password));
       jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT u.id,r.id FROM users u CROSS JOIN roles r WHERE u.username=? AND r.code='ADMIN'",username);
    }
}
