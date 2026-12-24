package cn.pixelstudio;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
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
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final Environment env;

    GradingDemoAccounts(AccountRepository accounts, PasswordEncoder encoder, Environment env) {
        this.accounts = accounts;
        this.encoder = encoder;
        this.env = env;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String product = accounts.engine();
        if (!"H2".equals(product) || !env.getProperty("PIXEL_GRADING_DISPOSABLE", Boolean.class, false))
            throw new IllegalStateException("grading-demo requires H2 and PIXEL_GRADING_DISPOSABLE=true. Use a disposable database only.");
        if (accounts.seeded(MARKER)) return;
        if (accounts.hasData())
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
            accounts.insert(account.getKey(), encoder.encode(passwords.get(account.getKey())), account.getValue());
        }
        accounts.markSeeded(MARKER);
    }
}
