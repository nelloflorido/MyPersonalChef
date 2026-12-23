package it.mypersonalchef.common.security;

import it.mypersonalchef.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/**
 * Minimal in-memory, per-IP fixed-window rate limit for POST /api/auth/login and /api/auth/register.
 * Limitations: state is per instance (not shared across nodes) and the client IP is
 * {@code getRemoteAddr()}; behind a reverse proxy configure forwarded headers handling
 * (server.forward-headers-strategy) or move the limit to the proxy / an API gateway.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> LIMITED_PATHS = Set.of("/api/auth/login", "/api/auth/register");

    private record Window(long startMillis, int count) {
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final AppProperties.RateLimit config;

    public RateLimitFilter(AppProperties props) {
        this.config = props.rateLimit();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !config.enabled()
                || !HttpMethod.POST.matches(request.getMethod())
                || !LIMITED_PATHS.contains(normalizedPath(request));
    }

    /**
     * Decoded path within the application (percent-decoding, ;params and context path removed), so
     * {@code /api/auth/%6cogin} is limited exactly like {@code /api/auth/login}, which is how Spring routes it.
     */
    private static String normalizedPath(HttpServletRequest request) {
        return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long now = System.currentTimeMillis();
        long windowMillis = config.window().toMillis();
        String key = normalizedPath(request) + "|" + request.getRemoteAddr();

        evictExpired(now, windowMillis);
        Window updated = windows.compute(key, (k, current) ->
                current == null || now - current.startMillis() >= windowMillis
                        ? new Window(now, 1)
                        : new Window(current.startMillis(), current.count() + 1));

        if (updated.count() > config.maxRequests()) {
            long retryAfter = Math.max(1, Duration.ofMillis(updated.startMillis() + windowMillis - now).toSeconds());
            response.setHeader("Retry-After", String.valueOf(retryAfter));
            ProblemDetailSecurityHandlers.write(response, HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests",
                    "Too many requests. Please try again later.");
            return;
        }
        chain.doFilter(request, response);
    }

    /** Cheap opportunistic cleanup so the map cannot grow without bound. */
    private void evictExpired(long now, long windowMillis) {
        if (windows.size() > 10_000) {
            windows.entrySet().removeIf(e -> now - e.getValue().startMillis() >= windowMillis);
        }
    }
}
