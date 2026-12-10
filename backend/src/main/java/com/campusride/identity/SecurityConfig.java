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
import com.campusride.staff.StaffIdentityStore;
import com.campusride.staff.StaffPrincipal;
import com.campusride.portal.PortalIdentity;

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8(); }
    @Bean SecurityFilterChain security(HttpSecurity http, IdentityStore store, StaffIdentityStore staff, PortalIdentity portals) throws Exception {
        http.authorizeHttpRequests(a -> a.requestMatchers("/api/v1/auth/csrf", "/api/v1/auth/login", "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password", "/api/v1/auth/activate", "/api/v1/staff/auth/login", "/api/v1/staff/auth/forgot-password", "/api/v1/staff/auth/reset-password", "/api/v1/staff/auth/activate", "/api/v1/portal/auth/parent/login", "/api/v1/portal/auth/parent/activate", "/api/v1/portal/auth/driver/login", "/api/v1/portal/auth/driver/activate", "/api/v1/system/status", "/actuator/health").permitAll()
            .requestMatchers("/api/v1/auth/logout", "/api/v1/auth/session").authenticated()
            .requestMatchers("/api/v1/staff/**").hasRole("TRANSPORT_ADMIN")
            .anyRequest().hasRole("STUDENT"))
            .httpBasic(b -> b.disable()).formLogin(f -> f.disable()).logout(l -> l.disable())
            .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> error(res, 401, "UNAUTHENTICATED"))
                .accessDeniedHandler((req, res, ex) -> error(res, 403, ex instanceof org.springframework.security.web.csrf.CsrfException ? "CSRF_INVALID" : "FORBIDDEN")))
            .addFilterBefore(new RateLimitFilter(), AnonymousAuthenticationFilter.class)
            .addFilterAfter(new CurrentAccountFilter(store,staff,portals), AnonymousAuthenticationFilter.class);
        return http.build();
    }
    static void error(HttpServletResponse response, int status, String code) throws IOException {
        response.setStatus(status); response.setContentType("application/json"); response.getWriter().write("{\"code\":\"" + code + "\"}");
    }
    static class CurrentAccountFilter extends OncePerRequestFilter {
        private final IdentityStore store; private final StaffIdentityStore staff; private final PortalIdentity portals;
        CurrentAccountFilter(IdentityStore store, StaffIdentityStore staff, PortalIdentity portals) { this.store = store; this.staff=staff; this.portals=portals; }
        @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
                boolean valid = auth.getPrincipal() instanceof PrincipalState p ? store.byId(p.userId()).filter(a -> a.sessionVersion() == p.sessionVersion()).isPresent() && auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_STUDENT")) : auth.getPrincipal() instanceof StaffPrincipal sp && staff.byId(sp.staffId()).filter(a->a.sessionVersion()==sp.sessionVersion()).isPresent() && auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_TRANSPORT_ADMIN"))
                    || auth.getPrincipal() instanceof PortalIdentity.Principal portal && portals.name(portal).isPresent()
                        && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + portal.role()));
                if (!valid) {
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
