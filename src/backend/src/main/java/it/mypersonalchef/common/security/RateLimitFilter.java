package it.mypersonalchef.common.security;

import it.mypersonalchef.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Autowired;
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

    /** Upper bound on tracked keys; beyond it (after a sweep) requests from new clients are rejected. */
    static final int DEFAULT_MAX_KEYS = 50_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong lastSweep = new AtomicLong(System.currentTimeMillis());
    private final AppProperties.RateLimit config;
    private final int maxKeys;

    @Autowired
    public RateLimitFilter(AppProperties props) {
        this(props, DEFAULT_MAX_KEYS);
    }

    RateLimitFilter(AppProperties props, int maxKeys) {
        this.config = props.rateLimit();
        this.maxKeys = maxKeys;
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
        String key = normalizedPath(request) + "|" + clientKey(request.getRemoteAddr());

        sweepIfDue(now, windowMillis);
        if (windows.size() >= maxKeys && !windows.containsKey(key)) {
            // Memory guard: the table is full of live windows, refuse new clients until entries expire.
            reject(response, windowMillis / 1000);
            return;
        }
        Window updated = windows.compute(key, (k, current) ->
                current == null || now - current.startMillis() >= windowMillis
                        ? new Window(now, 1)
                        : new Window(current.startMillis(), current.count() + 1));

        if (updated.count() > config.maxRequests()) {
            long retryAfter = Math.max(1, Duration.ofMillis(updated.startMillis() + windowMillis - now).toSeconds());
            reject(response, retryAfter);
            return;
        }
        chain.doFilter(request, response);
    }

    private static void reject(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setHeader("Retry-After", String.valueOf(Math.max(1, retryAfterSeconds)));
        ProblemDetailSecurityHandlers.write(response, HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests",
                "Too many requests. Please try again later.");
    }

    /** IPv4 as is; IPv6 collapsed to its /64 prefix (one subscriber owns a whole /64, so it cannot rotate inside it). */
    static String clientKey(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.indexOf(':') < 0) {
            return remoteAddr;
        }
        try {
            InetAddress address = InetAddress.ofLiteral(remoteAddr);
            if (address instanceof Inet4Address v4) { // IPv4-mapped (::ffff:a.b.c.d): same client as plain IPv4
                return v4.getHostAddress();
            }
            if (address instanceof Inet6Address v6) {
                byte[] a = v6.getAddress();
                return HexFormat.of().formatHex(a, 0, 8) + "::/64";
            }
        } catch (IllegalArgumentException e) {
            // not a literal address: fall through and use it verbatim
        }
        return remoteAddr;
    }

    /** Removes expired windows at most once per window length, so the cost is not paid on every request. */
    private void sweepIfDue(long now, long windowMillis) {
        long last = lastSweep.get();
        if (now - last >= windowMillis && lastSweep.compareAndSet(last, now)) {
            windows.entrySet().removeIf(e -> now - e.getValue().startMillis() >= windowMillis);
        }
    }

    int trackedKeys() {
        return windows.size();
    }
}
