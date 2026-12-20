package cn.pixelstudio;

import java.util.ArrayList;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class AccountService {
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;

    AccountService(AccountRepository accounts, PasswordEncoder encoder) {
        this.accounts = accounts;
        this.encoder = encoder;
    }

    record Profile(String username, List<String> roles, List<String> permissions, List<String> authorities) {}

    Profile profile(Authentication auth) {
        var all = auth.getAuthorities().stream().map(a -> a.getAuthority()).sorted().toList();
        return new Profile(auth.getName(),
            all.stream().filter(a -> a.startsWith("ROLE_")).map(a -> a.substring(5)).toList(),
            all.stream().filter(a -> !a.startsWith("ROLE_")).toList(), all);
    }

    void checkDatabase() {
        accounts.ping();
    }

    @Transactional
    public void register(String username, String password) {
        try {
            accounts.insert(username, encoder.encode(password), "CREATOR");
        } catch (DuplicateKeyException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
        }
    }

    @Transactional(readOnly = true)
    public PixelPrincipal principal(String username) {
        var row = accounts.find(username)
            .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
        var authorities = new ArrayList<>(accounts.permissions(row.id()));
        accounts.roles(row.id()).forEach(role -> authorities.add("ROLE_" + role));
        return new PixelPrincipal(row.id(), row.username(), row.hash(), row.enabled(),
            authorities.toArray(String[]::new));
    }

    boolean active(PixelPrincipal principal) {
        return accounts.active(principal.accountId(), principal.getUsername());
    }
}
