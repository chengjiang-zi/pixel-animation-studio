package cn.pixelstudio;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
    @Bean UserDetailsService userDetails(AccountService accounts) {
        return accounts::principal;
    }

    @Bean SecurityFilterChain filterChain(HttpSecurity http,AccountService accounts,com.fasterxml.jackson.databind.ObjectMapper mapper,
            @org.springframework.beans.factory.annotation.Value("${server.servlet.session.cookie.name:JSESSIONID}") String cookieName) throws Exception {
        http.authorizeHttpRequests(a -> a
            .requestMatchers(org.springframework.http.HttpMethod.GET,"/","/index.html","/assets/**","/favicon.ico").permitAll()
            .requestMatchers("/api/health","/api/csrf","/api/register","/api/login").permitAll()
            .requestMatchers("/api/reviews","/api/reviews/**").hasAuthority("ANIMATION_REVIEW")
            .requestMatchers("/api/admin/**").hasAuthority("RBAC_ADMIN")
            .requestMatchers(org.springframework.http.HttpMethod.GET,"/api/projects/**").hasAuthority("PROJECT_READ")
            .requestMatchers(org.springframework.http.HttpMethod.DELETE,"/api/projects/**").hasAuthority("PROJECT_DELETE")
            .requestMatchers("/api/projects/**").hasAuthority("PROJECT_WRITE")
            .anyRequest().authenticated())
            .formLogin(f -> f.loginProcessingUrl("/api/login")
                .successHandler((req,res,auth)->res.setStatus(HttpServletResponse.SC_NO_CONTENT))
                .failureHandler((req,res,e)->ApiErrors.security(res,mapper,org.springframework.http.HttpStatus.UNAUTHORIZED,"INVALID_CREDENTIALS","Invalid credentials")))
            .logout(l -> l.logoutUrl("/api/logout").invalidateHttpSession(true).clearAuthentication(true)
                .deleteCookies(cookieName).logoutSuccessHandler((req,res,auth)->res.setStatus(204)))
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req,res,ex)->ApiErrors.security(res,mapper,org.springframework.http.HttpStatus.UNAUTHORIZED,"AUTH_REQUIRED","Authentication required"))
                .accessDeniedHandler((req,res,ex)->ApiErrors.security(res,mapper,org.springframework.http.HttpStatus.FORBIDDEN,"ACCESS_DENIED","Access denied")));
        http.addFilterBefore(new ActiveUserFilter(accounts,mapper),org.springframework.security.web.access.intercept.AuthorizationFilter.class);
        return http.build();
    }
}
