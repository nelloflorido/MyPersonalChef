package it.mypersonalchef.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import it.mypersonalchef.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@TestPropertySource(properties = {"app.rate-limit.enabled=true", "app.rate-limit.max-requests=3",
        "app.rate-limit.window=1m"})
class RateLimitIntegrationTest extends AbstractIntegrationTest {

    /** Each test uses its own client IP: the limiter state lives as long as the shared Spring context. */
    private String ip = "10.0.0.1";

    @org.junit.jupiter.api.BeforeEach
    void newClientIp() {
        ip = "10.1." + (java.util.concurrent.ThreadLocalRandom.current().nextInt(250)) + "."
                + (java.util.concurrent.ThreadLocalRandom.current().nextInt(250) + 1);
    }

    private MvcResult login() throws Exception {
        return mvc.perform(post("/api/auth/login").with(req -> {
                    req.setRemoteAddr(ip);
                    return req;
                }).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"x@example.com\",\"password\":\"Password123x\"}")).andReturn();
    }

    @Test
    void loginIsRateLimitedPerIpWith429AndRetryAfter() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(login().getResponse().getStatus()).isEqualTo(401);
        }
        MvcResult limited = login();
        assertThat(limited.getResponse().getStatus()).isEqualTo(429);
        assertThat(limited.getResponse().getContentType()).contains("application/problem+json");
        assertThat(Long.parseLong(limited.getResponse().getHeader("Retry-After"))).isBetween(1L, 60L);
    }

    private int postRaw(String rawPath, String body) throws Exception {
        return mvc.perform(post(java.net.URI.create(rawPath)).with(req -> {
                    req.setRemoteAddr(ip);
                    return req;
                }).contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void percentEncodedLoginPathIsStillRateLimited() throws Exception {
        String body = "{\"email\":\"x@example.com\",\"password\":\"Password123x\"}";
        for (int i = 0; i < 3; i++) {
            assertThat(postRaw("/api/auth/%6cogin", body)).isEqualTo(401); // routed to login
        }
        assertThat(postRaw("/api/auth/%6cogin", body)).isEqualTo(429);
        // Same bucket as the plain path.
        assertThat(login().getResponse().getStatus()).isEqualTo(429);
    }

    @Test
    void percentEncodedRegisterPathIsStillRateLimited() throws Exception {
        String invalid = "{}"; // 400 from validation, but counted by the filter
        for (int i = 0; i < 3; i++) {
            assertThat(postRaw("/api/auth/regist%65r", invalid)).isEqualTo(400);
        }
        assertThat(postRaw("/api/auth/regist%65r", invalid)).isEqualTo(429);
        assertThat(postRaw("/api/auth/register", invalid)).isEqualTo(429);
    }

    @Test
    void refreshIsNotRateLimitedByThisFilter() throws Exception {
        for (int i = 0; i < 6; i++) {
            assertThat(mvc.perform(post("/api/auth/refresh")).andReturn().getResponse().getStatus()).isEqualTo(401);
        }
    }

    @Test
    void pathVariantsAndMethodsDoNotBypassTheLimit() throws Exception {
        String body = "{\"email\":\"x@example.com\",\"password\":\"Password123x\"}";
        for (int i = 0; i < 3; i++) {
            assertThat(login().getResponse().getStatus()).isEqualTo(401);
        }
        // Variants either are counted/limited (429) or do not reach the login handler at all (4xx routing
        // errors or a firewall rejection); none may answer like the login endpoint (401/200/400).
        for (String path : new String[] {"//api/auth/login", "/api/auth/login;jsessionid=x", "/api/auth/login/",
                "/api/auth/LOGIN", "/api/auth/%6cogin", "/api/auth/./login", "/api/auth//login"}) {
            int status;
            try {
                // requestURI set verbatim: java.net.URI would read a leading "//" as an authority.
                status = mvc.perform(post("/api/auth/login").with(req -> {
                    req.setRequestURI(path);
                    req.setRemoteAddr(ip);
                    return req;
                }).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getStatus();
            } catch (jakarta.servlet.ServletException e) {
                continue; // rejected by the HTTP firewall
            }
            assertThat(status).as(path).isIn(429, 404, 405, 400); // 400 = HTTP firewall rejection (the body itself is valid)
        }
        // GET is not limited (and not routed to login) and must not consume the quota of POST.
        int get = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/auth/login").with(req -> {
                    req.setRemoteAddr(ip);
                    return req;
                })).andReturn().getResponse().getStatus();
        assertThat(get).isIn(404, 405);
        assertThat(login().getResponse().getStatus()).isEqualTo(429);
    }
}
