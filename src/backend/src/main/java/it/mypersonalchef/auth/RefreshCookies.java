package it.mypersonalchef.auth;

import it.mypersonalchef.config.AppProperties;
import java.time.Duration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** Builds the refresh cookie: HttpOnly, SameSite=Strict, confined to /api/auth. */
@Component
public class RefreshCookies {

    public static final String NAME = "refresh_token";
    private static final String PATH = "/api/auth";

    private final boolean secure;

    public RefreshCookies(AppProperties props, Environment env) {
        this.secure = props.security().refresh().cookieSecure();
        if (!secure && !env.acceptsProfiles(Profiles.of("dev", "test"))) {
            throw new IllegalStateException(
                    "app.security.refresh.cookie-secure (COOKIE_SECURE) must be true outside the dev and test profiles");
        }
    }

    public String create(String rawToken, Duration maxAge) {
        return build(rawToken, maxAge).toString();
    }

    public String clear() {
        return build("", Duration.ZERO).toString();
    }

    private ResponseCookie build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(PATH)
                .maxAge(maxAge)
                .build();
    }
}
