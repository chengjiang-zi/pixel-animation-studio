package cn.pixelstudio;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

final class ActiveUserFilter extends OncePerRequestFilter {
    private final AccountService accounts;
    private final com.fasterxml.jackson.databind.ObjectMapper mapper;
    ActiveUserFilter(AccountService accounts,com.fasterxml.jackson.databind.ObjectMapper mapper){this.accounts=accounts;this.mapper=mapper;}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
        throws ServletException,IOException {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth!=null&&auth.isAuthenticated()&&!(auth instanceof AnonymousAuthenticationToken)){
            if (!(auth.getPrincipal() instanceof PixelPrincipal principal) || !accounts.active(principal)){
                var session=request.getSession(false);
                if(session!=null)session.invalidate();
                SecurityContextHolder.clearContext();
                ApiErrors.security(response,mapper,org.springframework.http.HttpStatus.UNAUTHORIZED,"AUTH_REQUIRED","Authentication required");
                return;
            }
        }
        chain.doFilter(request,response);
    }
}
