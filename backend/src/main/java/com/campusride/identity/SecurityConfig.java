package com.campusride.identity;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8(); }
    @Bean SecurityFilterChain security(HttpSecurity http, IdentityStore store) throws Exception {
        http.authorizeHttpRequests(a -> a.requestMatchers("/api/v1/auth/csrf", "/api/v1/auth/login", "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password", "/api/v1/auth/activate", "/api/v1/system/status", "/actuator/health").permitAll().anyRequest().authenticated())
            .httpBasic(b -> b.disable()).formLogin(f -> f.disable()).logout(l -> l.disable())
            .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> error(res, 401, "UNAUTHENTICATED"))
                .accessDeniedHandler((req, res, ex) -> error(res, 403, ex instanceof org.springframework.security.web.csrf.CsrfException ? "CSRF_INVALID" : "FORBIDDEN")))
            .addFilterBefore(new RateLimitFilter(), AnonymousAuthenticationFilter.class)
            .addFilterAfter(new CurrentAccountFilter(store), AnonymousAuthenticationFilter.class);
        return http.build();
    }
    static void error(HttpServletResponse response, int status, String code) throws IOException {
        response.setStatus(status); response.setContentType("application/json"); response.getWriter().write("{\"code\":\"" + code + "\"}");
    }
    static class CurrentAccountFilter extends OncePerRequestFilter {
        private final IdentityStore store;
        CurrentAccountFilter(IdentityStore store) { this.store = store; }
        @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
                if (!(auth.getPrincipal() instanceof PrincipalState p) || store.byId(p.userId()).filter(a -> a.sessionVersion() == p.sessionVersion()).isEmpty()) {
                    SecurityContextHolder.clearContext();
                    var session = req.getSession(false); if (session != null) session.invalidate();
                    if (req.getRequestURI().equals("/api/v1/system/status") || req.getRequestURI().equals("/actuator/health")) { chain.doFilter(req, res); return; }
                    error(res, 401, "UNAUTHENTICATED"); return;
                }
            }
            chain.doFilter(req, res);
        }
    }
}
