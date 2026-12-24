package cn.pixelstudio;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@org.springframework.context.annotation.Profile("!grading-demo")
class AdminBootstrap implements ApplicationRunner {
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final String username,password;
    AdminBootstrap(AccountRepository accounts, PasswordEncoder encoder,
       @Value("${PIXEL_ADMIN_USERNAME:}") String username,@Value("${PIXEL_ADMIN_PASSWORD:}") String password) {
       this.accounts=accounts;this.encoder=encoder;this.username=username;this.password=password;
    }
    @Override @Transactional public void run(ApplicationArguments args) {
       if(username.isBlank() && password.isBlank()) return;
       if(!username.matches("[A-Za-z0-9_]{3,50}") || !password.matches("(?=.*[A-Za-z])(?=.*[0-9])[!-~]{12,60}"))
           throw new IllegalStateException("Configure a valid bootstrap administrator username and a strong password");
       if (accounts.hasAdmin()) return;
       if (accounts.find(username).isPresent())
           throw new IllegalStateException("Bootstrap must use a new, unused administrator username");
       accounts.insert(username, encoder.encode(password), "ADMIN");
    }
}
