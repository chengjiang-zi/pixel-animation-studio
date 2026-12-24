package cn.pixelstudio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AccountController {
    private final AccountService accounts;

    AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    record Registration(@NotBlank @Pattern(regexp="[A-Za-z0-9_]{3,50}") String username,
        @NotBlank @Size(min=6,max=60) @Pattern(regexp="(?=.*[A-Za-z])(?=.*[0-9])[\\x21-\\x7e]+") String password) {}
    @GetMapping("/health") Map<String,String> health() { accounts.checkDatabase(); return Map.of("status","UP"); }
    @GetMapping("/csrf") Map<String,String> csrf(CsrfToken token) { return Map.of("token",token.getToken(),"headerName",token.getHeaderName()); }
    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
    void register(@Valid @RequestBody Registration input) {
        accounts.register(input.username(), input.password());
    }

    @GetMapping("/me") AccountService.Profile me(Authentication auth) {
        return accounts.profile(auth);
    }
}
