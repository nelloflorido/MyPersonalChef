package it.mypersonalchef.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Typed view of the {@code app.*} configuration. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @DefaultValue("2026-01") String termsVersion,
        Security security,
        RateLimit rateLimit) {

    public record Security(Jwt jwt, Refresh refresh, Login login, Cors cors) {
    }

    public record Jwt(
            @DefaultValue("mypersonalchef") String issuer,
            String privateKey,
            String publicKey,
            @DefaultValue("15m") Duration accessTokenTtl) {
    }

    public record Refresh(
            @DefaultValue("7d") Duration ttl,
            @DefaultValue("true") boolean cookieSecure) {
    }

    public record Login(
            @DefaultValue("5") int maxFailedAttempts,
            @DefaultValue("15m") Duration window,
            @DefaultValue("15m") Duration lockDuration) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record RateLimit(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("10") int maxRequests,
            @DefaultValue("1m") Duration window) {
    }
}
