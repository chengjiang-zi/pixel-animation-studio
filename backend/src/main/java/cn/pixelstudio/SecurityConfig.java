package cn.pixelstudio;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean UserDetailsService userDetails(JdbcTemplate jdbc) {
        return username -> {
            var found = jdbc.query("SELECT username,password_hash,enabled,id FROM users WHERE username=?",
                (r,n) -> new Object[]{r.getString(1),r.getString(2),r.getBoolean(3),r.getLong(4)}, username);
            if (found.isEmpty()) throw new UsernameNotFoundException("Invalid credentials");
            var row = found.getFirst();
            var authorities = jdbc.queryForList("SELECT DISTINCT p.code FROM permissions p JOIN role_permissions rp ON p.id=rp.permission_id JOIN user_roles ur ON ur.role_id=rp.role_id JOIN users u ON u.id=ur.user_id WHERE u.username=?", String.class, username);
            var roles = jdbc.queryForList("SELECT r.code FROM roles r JOIN user_roles ur ON r.id=ur.role_id JOIN users u ON u.id=ur.user_id WHERE u.username=?", String.class, username);
            roles.forEach(role -> authorities.add("ROLE_" + role));
            return new PixelPrincipal((Long)row[3],(String)row[0],(String)row[1],(Boolean)row[2],authorities.toArray(String[]::new));
        };
    }
    @Bean SecurityFilterChain filterChain(HttpSecurity http,JdbcTemplate jdbc,com.fasterxml.jackson.databind.ObjectMapper mapper) throws Exception {
        http.authorizeHttpRequests(a -> a
            .requestMatchers(org.springframework.http.HttpMethod.GET,"/","/index.html","/assets/**","/favicon.ico").permitAll()
            .requestMatchers("/api/health","/api/csrf","/api/register","/api/login").permitAll()
            .requestMatchers("/api/reviews","/api/reviews/**").hasAuthority("ANIMATION_REVIEW")
            .requestMatchers("/api/admin/**").hasAuthority("RBAC_ADMIN")
            .requestMatchers(org.springframework.http.HttpMethod.GET,"/api/projects/**").hasAuthority("PROJECT_READ")
            .requestMatchers("/api/projects/**").hasAuthority("PROJECT_WRITE")
            .anyRequest().authenticated())
            .formLogin(f -> f.loginProcessingUrl("/api/login")
                .successHandler((req,res,auth)->res.setStatus(HttpServletResponse.SC_NO_CONTENT))
                .failureHandler((req,res,e)->ApiErrors.security(res,mapper,org.springframework.http.HttpStatus.UNAUTHORIZED,"INVALID_CREDENTIALS","Invalid credentials")))
            .logout(l -> l.logoutUrl("/api/logout").invalidateHttpSession(true).clearAuthentication(true)
                .deleteCookies("JSESSIONID").logoutSuccessHandler((req,res,auth)->res.setStatus(204)))
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req,res,ex)->ApiErrors.security(res,mapper,org.springframework.http.HttpStatus.UNAUTHORIZED,"AUTH_REQUIRED","Authentication required"))
                .accessDeniedHandler((req,res,ex)->ApiErrors.security(res,mapper,org.springframework.http.HttpStatus.FORBIDDEN,"ACCESS_DENIED","Access denied")));
        http.addFilterBefore(new ActiveUserFilter(jdbc,mapper),org.springframework.security.web.access.intercept.AuthorizationFilter.class);
        return http.build();
    }
}
