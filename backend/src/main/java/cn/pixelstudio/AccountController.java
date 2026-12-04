package cn.pixelstudio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AccountController {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    AccountController(JdbcTemplate jdbc, PasswordEncoder encoder) { this.jdbc=jdbc; this.encoder=encoder; }
    record Registration(@NotBlank @Pattern(regexp="[A-Za-z0-9_]{3,50}") String username,
        @NotBlank @Size(min=6,max=60) @Pattern(regexp="(?=.*[A-Za-z])(?=.*[0-9])[\\x21-\\x7e]+") String password) {}
    @GetMapping("/health") Map<String,String> health() { jdbc.queryForObject("SELECT 1",Integer.class); return Map.of("status","UP"); }
    @GetMapping("/csrf") Map<String,String> csrf(CsrfToken token) { return Map.of("token",token.getToken(),"headerName",token.getHeaderName()); }
    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED) @Transactional
    void register(@Valid @RequestBody Registration input) {
        try { jdbc.update("INSERT INTO users(username,password_hash) VALUES (?,?)",input.username(),encoder.encode(input.password())); }
        catch(DuplicateKeyException e) { throw new ResponseStatusException(HttpStatus.CONFLICT,"Username already exists"); }
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT u.id,r.id FROM users u CROSS JOIN roles r WHERE u.username=? AND r.code='CREATOR'",input.username());
    }
    @GetMapping("/me") Map<String,Object> me(Authentication auth) {
        return Map.of("username",auth.getName(),"authorities",auth.getAuthorities().stream().map(a->a.getAuthority()).toList());
    }
}
