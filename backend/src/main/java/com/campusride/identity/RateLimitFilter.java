package com.campusride.identity;
import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

public class RateLimitFilter extends OncePerRequestFilter {
    private static final Set<String> PATHS = Set.of("/api/v1/auth/login", "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password", "/api/v1/auth/activate", "/api/v1/staff/auth/login", "/api/v1/staff/auth/forgot-password", "/api/v1/staff/auth/reset-password", "/api/v1/staff/auth/activate", "/api/v1/portal/auth/parent/login", "/api/v1/portal/auth/parent/activate", "/api/v1/portal/auth/driver/login", "/api/v1/portal/auth/driver/activate");
    private final Map<String, Bucket> buckets = new HashMap<>();
    private final Clock clock = Clock.systemUTC();
    private record Bucket(long start, int count) {}
    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        if ("POST".equals(req.getMethod()) && PATHS.contains(req.getRequestURI()) && !allow(req.getRemoteAddr() + ":" + req.getRequestURI())) {
            res.setHeader("Retry-After", "60"); SecurityConfig.error(res, 429, "RATE_LIMITED"); return;
        }
        chain.doFilter(req, res);
    }
    synchronized boolean allow(String key) {
        long now = clock.millis(); buckets.entrySet().removeIf(e -> now - e.getValue().start() >= 60000);
        if (!buckets.containsKey(key) && buckets.size() >= 10000) return false;
        Bucket b = buckets.get(key);
        if (b == null) { buckets.put(key, new Bucket(now, 1)); return true; }
        if (b.count() >= 5) return false;
        buckets.put(key, new Bucket(b.start(), b.count() + 1)); return true;
    }
}
