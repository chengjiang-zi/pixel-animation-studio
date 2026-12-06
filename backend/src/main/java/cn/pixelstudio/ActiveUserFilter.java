package cn.pixelstudio;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

final class ActiveUserFilter extends OncePerRequestFilter {
    private final JdbcTemplate jdbc;
    ActiveUserFilter(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
        throws ServletException,IOException {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth!=null&&auth.isAuthenticated()&&!(auth instanceof AnonymousAuthenticationToken)){
            Integer active=auth.getPrincipal() instanceof PixelPrincipal principal ? jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE id=? AND username=? AND enabled=TRUE",Integer.class,principal.accountId(),auth.getName()) : 0;
            if(active==null||active==0){
                var session=request.getSession(false);
                if(session!=null)session.invalidate();
                SecurityContextHolder.clearContext();
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
        }
        chain.doFilter(request,response);
    }
}
