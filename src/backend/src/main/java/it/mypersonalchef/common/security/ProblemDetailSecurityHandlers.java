package it.mypersonalchef.common.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/** 401/403 raised inside the security filter chain, rendered as RFC 9457 problem+json. */
public final class ProblemDetailSecurityHandlers {

    private ProblemDetailSecurityHandlers() {
    }

    public static AuthenticationEntryPoint authenticationEntryPoint() {
        BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
        return (request, response, ex) -> {
            // Sets the WWW-Authenticate header and the 401 status; the body is written below.
            bearer.commence(request, response, ex);
            write(response, HttpStatus.UNAUTHORIZED, "Unauthorized", "Authentication is required.");
        };
    }

    public static AccessDeniedHandler accessDeniedHandler() {
        return (request, response, ex) ->
                write(response, HttpStatus.FORBIDDEN, "Forbidden", "You do not have permission to access this resource.");
    }

    /** Writes a problem body; titles and details are fixed strings, so no escaping is needed. */
    public static void write(HttpServletResponse response, HttpStatus status, String title, String detail)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"" + title
                + "\",\"status\":" + status.value() + ",\"detail\":\"" + detail + "\"}");
    }
}
