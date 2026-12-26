package it.mypersonalchef.auth;

import static it.mypersonalchef.support.TestFixtures.VALID_PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import it.mypersonalchef.support.AbstractIntegrationTest;
import it.mypersonalchef.user.ChefProfileStatus;
import it.mypersonalchef.user.Role;
import it.mypersonalchef.user.User;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.test.web.servlet.MvcResult;

class AuthIntegrationTest extends AbstractIntegrationTest {

    private static final String UA = "JUnit-Agent/1.0";

    @Autowired
    private JwtDecoder jwtDecoder;
    @Autowired
    private JwtEncoder jwtEncoder;

    // ---------- helpers ----------

    private static String registerJson(String email, String password, String role, Boolean privacy,
                                       String chefProfileJson) {
        return """
                {"email":"%s","password":"%s","firstName":"Mario","lastName":"Rossi","role":%s,
                 "privacyAccepted":%s,"chefProfile":%s}
                """.formatted(email, password, role == null ? "null" : "\"" + role + "\"", privacy,
                chefProfileJson == null ? "null" : chefProfileJson);
    }

    private static final String CHEF_PROFILE =
            "{\"displayName\":\"Chef Mario\",\"city\":\"Milano\",\"bio\":\"Cucina\",\"cuisines\":[\"italiana\"]}";

    private MvcResult register(String email, String role) throws Exception {
        String profile = "CHEF".equals(role) ? CHEF_PROFILE : null;
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerJson(email, VALID_PASSWORD, role, true, profile))).andReturn();
    }

    private MvcResult login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .header("User-Agent", UA)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password))).andReturn();
    }

    private static String cookieValue(MvcResult result) {
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).isNotNull().startsWith("refresh_token=");
        return setCookie.substring("refresh_token=".length(), setCookie.indexOf(';'));
    }

    private MvcResult refresh(String token) throws Exception {
        var request = post("/api/auth/refresh");
        if (token != null) {
            request = request.cookie(new Cookie("refresh_token", token));
        }
        return mvc.perform(request).andReturn();
    }

    private static String accessToken(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    private String registerAndLoginToken(String email) throws Exception {
        assertThat(register(email, "CLIENTE").getResponse().getStatus()).isEqualTo(201);
        return accessToken(login(email, VALID_PASSWORD));
    }

    // ---------- full flow ----------

    @Test
    void fullFlowRegisterLoginMeRefreshLogout() throws Exception {
        MvcResult registered = register("Mario@Example.com", "CLIENTE");
        assertThat(registered.getResponse().getStatus()).isEqualTo(201);
        // No automatic login on registration: no token, no cookie.
        assertThat(registered.getResponse().getHeader("Set-Cookie")).isNull();
        assertThat(registered.getResponse().getContentAsString()).doesNotContain("accessToken");

        MvcResult loggedIn = login("mario@example.com", VALID_PASSWORD);
        assertThat(loggedIn.getResponse().getStatus()).isEqualTo(200);
        assertThat(loggedIn.getResponse().getHeader("Cache-Control")).contains("no-store");
        String access = accessToken(loggedIn);
        String refreshToken = cookieValue(loggedIn);

        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("mario@example.com"))
                .andExpect(jsonPath("$.role").value("CLIENTE"))
                .andExpect(jsonPath("$.firstName").value("Mario"));

        MvcResult refreshed = refresh(refreshToken);
        assertThat(refreshed.getResponse().getStatus()).isEqualTo(200);
        String newRefreshToken = cookieValue(refreshed);
        assertThat(newRefreshToken).isNotEqualTo(refreshToken);
        String newAccess = accessToken(refreshed);
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + newAccess))
                .andExpect(status().isOk());

        mvc.perform(post("/api/auth/logout").cookie(new Cookie("refresh_token", newRefreshToken)))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));

        assertThat(refresh(newRefreshToken).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void registerDoesNotStoreClearTextPasswordAndStoresRefreshTokenOnlyHashed() throws Exception {
        register("mario@example.com", "CLIENTE");
        MvcResult loggedIn = login("mario@example.com", VALID_PASSWORD);
        String raw = cookieValue(loggedIn);

        User user = mongo.findOne(Query.query(Criteria.where("email").is("mario@example.com")), User.class);
        assertThat(user.getPasswordHash()).startsWith("{bcrypt}").doesNotContain(VALID_PASSWORD);
        assertThat(user.getPrivacyAcceptedAt()).isNotNull();
        assertThat(user.getTermsVersion()).isEqualTo("2026-01");
        assertThat(user.getLastLoginAt()).isNotNull();
        assertThat(user.getCreatedAt()).isNotNull();

        List<RefreshToken> tokens = mongo.findAll(RefreshToken.class);
        assertThat(tokens).hasSize(1);
        assertThat(tokens.getFirst().getTokenHash()).isNotEqualTo(raw).hasSize(64);
        assertThat(tokens.getFirst().getUserAgent()).isEqualTo(UA);
        assertThat(tokens.getFirst().getExpiresAt()).isAfter(Instant.now().plus(Duration.ofDays(6)));
    }

    // ---------- register ----------

    @Test
    void registersChefWithIncompleteProfile() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("chef@example.com", VALID_PASSWORD, "CHEF", true, CHEF_PROFILE)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CHEF"))
                .andExpect(jsonPath("$.chefProfile.status").value("INCOMPLETE"))
                .andExpect(jsonPath("$.chefProfile.city").value("Milano"));
        User user = mongo.findOne(Query.query(Criteria.where("email").is("chef@example.com")), User.class);
        assertThat(user.getChefProfile().getStatus()).isEqualTo(ChefProfileStatus.INCOMPLETE);
    }

    @Test
    void registerResponseAndMeNeverExposeSensitiveFields() throws Exception {
        MvcResult registered = register("mario@example.com", "CLIENTE");
        String access = accessToken(login("mario@example.com", VALID_PASSWORD));
        String me = mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + access))
                .andReturn().getResponse().getContentAsString();

        for (String body : List.of(registered.getResponse().getContentAsString(), me)) {
            Map<String, Object> json = JsonPath.read(body, "$");
            assertThat(json.keySet()).containsExactlyInAnyOrder("id", "email", "firstName", "lastName", "role",
                    "chefProfile", "createdAt");
            assertThat(body).doesNotContain("passwordHash", "failedLoginAttempts", "lockedUntil", "enabled",
                    "version", "privacyAcceptedAt", "bcrypt", VALID_PASSWORD);
        }
    }

    @Test
    void duplicateEmailReturns409EvenWithDifferentCase() throws Exception {
        assertThat(register("mario@example.com", "CLIENTE").getResponse().getStatus()).isEqualTo(201);
        MvcResult dup = register("  MARIO@example.com", "CHEF");
        assertThat(dup.getResponse().getStatus()).isEqualTo(409);
        assertThat(dup.getResponse().getContentType()).contains("application/problem+json");
        assertThat(mongo.count(new Query(), User.class)).isEqualTo(1);
    }

    @Test
    void concurrentRegistrationsOfSameEmailYieldExactlyOneCreated() throws Exception {
        int n = 6;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                Callable<Integer> task = () -> {
                    start.await();
                    return register("race@example.com", "CLIENTE").getResponse().getStatus();
                };
                futures.add(pool.submit(task));
            }
            start.countDown();
            List<Integer> statuses = new java.util.ArrayList<>();
            for (Future<Integer> f : futures) {
                statuses.add(f.get());
            }
            assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
            assertThat(statuses).filteredOn(s -> s == 409).hasSize(n - 1);
            assertThat(mongo.count(new Query(), User.class)).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void invalidInputReturns400WithErrorsArray() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("not-an-email", "short", "CLIENTE", false, null)))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("problem+json")))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors[?(@.field=='email')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field=='password')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field=='privacyAccepted')]").exists());
        assertThat(mongo.count(new Query(), User.class)).isZero();
    }

    @Test
    void passwordRulesAreEnforcedOverHttp() throws Exception {
        for (String bad : List.of("abcdefghij", "1234567890", "abc123", "a".repeat(72) + "1")) {
            mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                            .content(registerJson("p@example.com", bad, "CLIENTE", true, null)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[?(@.field=='password')]").exists());
        }
    }

    @Test
    void multiBytePasswordOver72BytesButUnder72CharsDoesNotCauseServerError() throws Exception {
        String password = "è".repeat(40) + "1"; // 41 chars, 81 UTF-8 bytes (bcrypt limit is 72 bytes)
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("bytes@example.com", password, "CLIENTE", true, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='password')]").exists());
        assertThat(mongo.count(new Query(), User.class)).isZero();
    }

    @Test
    void loginWithMultiBytePasswordOver72BytesReturns400NotServerError() throws Exception {
        register("mario@example.com", "CLIENTE");
        String password = "è".repeat(40) + "1"; // 41 chars, 81 UTF-8 bytes
        for (String email : List.of("mario@example.com", "ghost@example.com")) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[?(@.field=='password')]").exists());
        }
    }

    @Test
    void adminSelfRegistrationIsRejected() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("admin@example.com", VALID_PASSWORD, "ADMIN", true, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='role')]").exists());
        assertThat(mongo.count(new Query(), User.class)).isZero();
    }

    @Test
    void chefProfileRulesPerRole() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("c1@example.com", VALID_PASSWORD, "CHEF", true, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='chefProfile')]").exists());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("c2@example.com", VALID_PASSWORD, "CLIENTE", true, CHEF_PROFILE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field=='chefProfile')]").exists());
    }

    @Test
    void malformedJsonAndUnknownRoleReturn400() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("x@example.com", VALID_PASSWORD, "SUPERUSER", true, null)))
                .andExpect(status().isBadRequest());
    }

    // ---------- login ----------

    @Test
    void wrongPasswordAndUnknownEmailGiveIdentical401() throws Exception {
        register("mario@example.com", "CLIENTE");
        MvcResult wrong = login("mario@example.com", "Wrong-password1");
        MvcResult unknown = login("ghost@example.com", "Wrong-password1");
        assertThat(wrong.getResponse().getStatus()).isEqualTo(401);
        assertThat(unknown.getResponse().getStatus()).isEqualTo(401);
        assertThat(wrong.getResponse().getContentAsString()).isEqualTo(unknown.getResponse().getContentAsString());
        assertThat(wrong.getResponse().getHeader("Set-Cookie")).isNull();
    }

    @Test
    void loginWithBlankFieldsReturns400() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    void fiveFailedLoginsLockTheAccountWith429AndRetryAfter() throws Exception {
        register("mario@example.com", "CLIENTE");
        for (int i = 0; i < 5; i++) {
            assertThat(login("mario@example.com", "Wrong-password1").getResponse().getStatus()).isEqualTo(401);
        }
        MvcResult locked = login("mario@example.com", VALID_PASSWORD); // correct password, still locked
        assertThat(locked.getResponse().getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(locked.getResponse().getHeader("Retry-After"))).isBetween(1L, 900L);
        User user = mongo.findOne(Query.query(Criteria.where("email").is("mario@example.com")), User.class);
        assertThat(user.getLockedUntil()).isAfter(Instant.now());
    }

    @Test
    void concurrentWrongLoginsNeverReturn500AndTheAccountGetsLocked() throws Exception {
        register("mario@example.com", "CLIENTE");
        int n = 12;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return login("mario@example.com", "Wrong-password1").getResponse().getStatus();
                }));
            }
            start.countDown();
            for (Future<Integer> f : futures) {
                assertThat(f.get()).isIn(401, 429);
            }
        } finally {
            pool.shutdownNow();
        }
        User user = mongo.findOne(Query.query(Criteria.where("email").is("mario@example.com")), User.class);
        assertThat(user.getLockedUntil()).isAfter(Instant.now());
        assertThat(login("mario@example.com", VALID_PASSWORD).getResponse().getStatus()).isEqualTo(429);
    }

    @Test
    void concurrentSuccessfulAndFailedLoginsDoNotCauseServerErrors() throws Exception {
        register("mario@example.com", "CLIENTE");
        int n = 8;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                String password = i % 2 == 0 ? VALID_PASSWORD : "Wrong-password1";
                futures.add(pool.submit(() -> {
                    start.await();
                    return login("mario@example.com", password).getResponse().getStatus();
                }));
            }
            start.countDown();
            for (Future<Integer> f : futures) {
                assertThat(f.get()).isIn(200, 401, 429);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void successfulLoginResetsFailureCounter() throws Exception {
        register("mario@example.com", "CLIENTE");
        for (int i = 0; i < 4; i++) {
            login("mario@example.com", "Wrong-password1");
        }
        assertThat(login("mario@example.com", VALID_PASSWORD).getResponse().getStatus()).isEqualTo(200);
        for (int i = 0; i < 4; i++) {
            assertThat(login("mario@example.com", "Wrong-password1").getResponse().getStatus()).isEqualTo(401);
        }
        assertThat(login("mario@example.com", VALID_PASSWORD).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void disabledAccountGets403OnlyWithCorrectPassword() throws Exception {
        register("mario@example.com", "CLIENTE");
        mongo.updateFirst(Query.query(Criteria.where("email").is("mario@example.com")),
                new org.springframework.data.mongodb.core.query.Update().set("enabled", false), User.class);
        assertThat(login("mario@example.com", VALID_PASSWORD).getResponse().getStatus()).isEqualTo(403);
        assertThat(login("mario@example.com", "Wrong-password1").getResponse().getStatus()).isEqualTo(401);
    }

    // ---------- refresh cookie ----------

    @Test
    void refreshCookieHasSecurityAttributes() throws Exception {
        register("mario@example.com", "CLIENTE");
        String setCookie = login("mario@example.com", VALID_PASSWORD).getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).contains("HttpOnly", "SameSite=Strict", "Path=/api/auth", "Max-Age=604800");
        // Secure is disabled by the test profile only (cookie-secure=false); default is true.
        assertThat(setCookie).doesNotContain("Secure");
    }

    @Test
    void refreshWithoutOrWithInvalidCookieReturns401() throws Exception {
        assertThat(refresh(null).getResponse().getStatus()).isEqualTo(401);
        assertThat(refresh("garbage").getResponse().getStatus()).isEqualTo(401);
        assertThat(refresh(null).getResponse().getContentType()).contains("application/problem+json");
    }

    @Test
    void reusingARotatedRefreshTokenRevokesTheWholeFamily() throws Exception {
        register("mario@example.com", "CLIENTE");
        String first = cookieValue(login("mario@example.com", VALID_PASSWORD));
        String second = cookieValue(refresh(first));

        assertThat(refresh(first).getResponse().getStatus()).isEqualTo(401); // reuse detected
        assertThat(refresh(second).getResponse().getStatus()).isEqualTo(401); // family revoked
        assertThat(mongo.findAll(RefreshToken.class)).allSatisfy(t -> assertThat(t.getRevokedAt()).isNotNull());
    }

    @Test
    void concurrentRefreshWithSameTokenSucceedsAtMostOnce() throws Exception {
        register("mario@example.com", "CLIENTE");
        String token = cookieValue(login("mario@example.com", VALID_PASSWORD));
        int n = 6;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return refresh(token).getResponse().getStatus();
                }));
            }
            start.countDown();
            int ok = 0;
            for (Future<Integer> f : futures) {
                if (f.get() == 200) {
                    ok++;
                }
            }
            assertThat(ok).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void loginsOnDifferentSessionsHaveIndependentFamilies() throws Exception {
        register("mario@example.com", "CLIENTE");
        String a = cookieValue(login("mario@example.com", VALID_PASSWORD));
        String b = cookieValue(login("mario@example.com", VALID_PASSWORD));
        mvc.perform(post("/api/auth/logout").cookie(new Cookie("refresh_token", a))).andExpect(status().isNoContent());
        assertThat(refresh(a).getResponse().getStatus()).isEqualTo(401);
        assertThat(refresh(b).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void refreshForDisabledUserReturns401() throws Exception {
        register("mario@example.com", "CLIENTE");
        String token = cookieValue(login("mario@example.com", VALID_PASSWORD));
        mongo.updateFirst(new Query(), new org.springframework.data.mongodb.core.query.Update().set("enabled", false),
                User.class);
        assertThat(refresh(token).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void logoutIsIdempotentAndClearsCookieAttributes() throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/logout")).andExpect(status().isNoContent()).andReturn();
        assertThat(result.getResponse().getHeader("Set-Cookie"))
                .contains("refresh_token=", "Max-Age=0", "Path=/api/auth", "HttpOnly", "SameSite=Strict");
        mvc.perform(post("/api/auth/logout").cookie(new Cookie("refresh_token", "unknown")))
                .andExpect(status().isNoContent());
    }

    // ---------- access token / protected endpoints ----------

    @Test
    void meWithoutOrWithInvalidTokenReturns401ProblemJson() throws Exception {
        mvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("problem+json")))
                .andExpect(header().exists("WWW-Authenticate"));
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me").header("Authorization", "Basic abc"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenAndTokenFromForeignIssuerAreRejected() throws Exception {
        registerAndLoginToken("mario@example.com");
        String id = mongo.findAll(User.class).getFirst().getId();
        String expired = encode(id, "CLIENTE", "mypersonalchef", Instant.now().minusSeconds(3600),
                Instant.now().minusSeconds(1800));
        String foreign = encode(id, "CLIENTE", "evil", Instant.now(), Instant.now().plusSeconds(900));
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + foreign))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        String token = registerAndLoginToken("mario@example.com");
        String[] parts = token.split("\\.");
        String forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"sub\":\"x\",\"role\":\"ADMIN\",\"iss\":\"mypersonalchef\",\"exp\":9999999999}".getBytes());
        mvc.perform(get("/api/users/me").header("Authorization",
                        "Bearer " + parts[0] + "." + forgedPayload + "." + parts[2]))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validTokenOfDeletedOrDisabledUserReturns401() throws Exception {
        String token = registerAndLoginToken("mario@example.com");
        mongo.updateFirst(new Query(), new org.springframework.data.mongodb.core.query.Update().set("enabled", false),
                User.class);
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        mongo.remove(new Query(), User.class);
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void jwtHasSubRoleAndFifteenMinuteLifetime() throws Exception {
        register("chef@example.com", "CHEF");
        Jwt jwt = jwtDecoder.decode(accessToken(login("chef@example.com", VALID_PASSWORD)));
        String id = mongo.findAll(User.class).getFirst().getId();

        assertThat(jwt.getSubject()).isEqualTo(id);
        assertThat(jwt.getClaimAsString("role")).isEqualTo(Role.CHEF.name());
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("mypersonalchef");
        assertThat(jwt.getClaims()).doesNotContainKeys("password", "email", "passwordHash");
        assertThat(jwt.getTokenValue()).isNotBlank();
        assertThat(JsonPath.<Integer>read(login("chef@example.com", VALID_PASSWORD).getResponse()
                .getContentAsString(), "$.expiresIn")).isEqualTo(900);
        assertThat(jwt.getHeaders()).containsEntry("alg", "RS256");
    }

    @Test
    void publicEndpointsAndUnknownPathsRequireNoOrFullAuth() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mvc.perform(get("/api/does-not-exist")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/login")).andExpect(status().is4xxClientError());
    }

    @Test
    void corsAllowsConfiguredOriginOnly() throws Exception {
        mvc.perform(options("/api/auth/login").header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mvc.perform(options("/api/auth/login").header("Origin", "http://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }


    // ---------- Bearer token ignored on /api/auth/** ----------

    private String expiredAccessToken() {
        String id = mongo.findAll(User.class).getFirst().getId();
        return encode(id, "CLIENTE", "mypersonalchef", Instant.now().minusSeconds(3600),
                Instant.now().minusSeconds(1800));
    }

    @Test
    void refreshAndLogoutWorkWithExpiredOrInvalidBearerToken() throws Exception {
        register("mario@example.com", "CLIENTE");
        String refreshToken = cookieValue(login("mario@example.com", VALID_PASSWORD));
        String expired = expiredAccessToken();

        MvcResult refreshed = mvc.perform(post("/api/auth/refresh")
                .header("Authorization", "Bearer " + expired)
                .cookie(new Cookie("refresh_token", refreshToken))).andReturn();
        assertThat(refreshed.getResponse().getStatus()).isEqualTo(200);
        String next = cookieValue(refreshed);

        MvcResult garbage = mvc.perform(post("/api/auth/refresh")
                .header("Authorization", "Bearer not.a.jwt")
                .cookie(new Cookie("refresh_token", next))).andReturn();
        assertThat(garbage.getResponse().getStatus()).isEqualTo(200);
        String last = cookieValue(garbage);

        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + expired)
                        .cookie(new Cookie("refresh_token", last)))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
        assertThat(refresh(last).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void loginAndRegisterAreNotRejectedBecauseOfAnExpiredBearerToken() throws Exception {
        register("mario@example.com", "CLIENTE");
        String expired = expiredAccessToken();
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + expired)
                        .content("{\"email\":\"mario@example.com\",\"password\":\"%s\"}".formatted(VALID_PASSWORD)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + expired)
                        .content(registerJson("new@example.com", VALID_PASSWORD, "CLIENTE", true, null)))
                .andExpect(status().isCreated());
        // Protected endpoints still reject it.
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    // ---------- atomic login-attempt reservation ----------

    @Autowired
    private LoginAttemptService loginAttemptService;

    private List<Integer> parallelLogins(int n, String password) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return login("mario@example.com", password).getResponse().getStatus();
                }));
            }
            start.countDown();
            List<Integer> statuses = new java.util.ArrayList<>();
            for (Future<Integer> f : futures) {
                statuses.add(f.get());
            }
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void parallelWrongLoginsLetAtMostMaxFailedAttemptsReachThePasswordComparison() throws Exception {
        register("mario@example.com", "CLIENTE");
        List<Integer> statuses = parallelLogins(20, "Wrong-password1");

        // 401 = reached the password comparison; 429 = refused before bcrypt.
        assertThat(statuses).allMatch(s -> s == 401 || s == 429);
        assertThat(statuses.stream().filter(s -> s == 401).count()).isEqualTo(5);
        assertThat(statuses.stream().filter(s -> s == 429).count()).isEqualTo(15);
        User user = mongo.findOne(new Query(), User.class);
        assertThat(user.getLockedUntil()).isAfter(Instant.now());
        assertThat(login("mario@example.com", VALID_PASSWORD).getResponse().getStatus()).isEqualTo(429);
    }

    @Test
    void fourConcurrentFailuresDoNotLockAndTheFifthDoes() throws Exception {
        register("mario@example.com", "CLIENTE");
        assertThat(parallelLogins(4, "Wrong-password1")).containsOnly(401);
        User user = mongo.findOne(new Query(), User.class);
        assertThat(user.getFailedLoginAttempts()).isEqualTo(4);
        assertThat(user.getLockedUntil()).isNull();

        assertThat(login("mario@example.com", "Wrong-password1").getResponse().getStatus()).isEqualTo(401);
        user = mongo.findOne(new Query(), User.class);
        assertThat(user.getLockedUntil()).isAfter(Instant.now());
        assertThat(user.getFailedLoginAttempts()).isZero();
    }

    @Test
    void recordSuccessNeverClearsALockSetByConcurrentFailures() throws Exception {
        register("mario@example.com", "CLIENTE");
        String id = mongo.findAll(User.class).getFirst().getId();
        Instant lockedUntil = Instant.now().plus(Duration.ofMinutes(10));
        mongo.updateFirst(new Query(), new org.springframework.data.mongodb.core.query.Update()
                .set("lockedUntil", lockedUntil).set("failedLoginAttempts", 2), User.class);

        loginAttemptService.recordSuccess(id);

        User user = mongo.findOne(new Query(), User.class);
        assertThat(user.getLockedUntil()).isNotNull().isAfter(Instant.now());
        assertThat(user.getFailedLoginAttempts()).isEqualTo(2);
    }

    @Test
    void atomicLoginAttemptUpdatesBumpVersionAndUpdatedAt() throws Exception {
        register("mario@example.com", "CLIENTE");
        User before = mongo.findOne(new Query(), User.class);
        Thread.sleep(20);
        login("mario@example.com", "Wrong-password1");
        User after = mongo.findOne(new Query(), User.class);
        assertThat(after.getVersion()).isGreaterThan(before.getVersion());
        assertThat(after.getUpdatedAt()).isAfter(before.getUpdatedAt());
    }

    // ---------- indexes ----------

    @Test
    void usersCollectionHasUniqueEmailIndex() {
        List<IndexInfo> indexes = mongo.indexOps(User.class).getIndexInfo();
        assertThat(indexes).anySatisfy(i -> {
            assertThat(i.getIndexFields()).extracting(f -> f.getKey()).containsExactly("email");
            assertThat(i.isUnique()).isTrue();
        });
    }

    @Test
    void failureWindowRestartsAfterItExpires() throws Exception {
        register("mario@example.com", "CLIENTE");
        for (int i = 0; i < 4; i++) {
            login("mario@example.com", "Wrong-password1");
        }
        // Push the window start back beyond the configured 15 minutes.
        mongo.updateFirst(new Query(), new org.springframework.data.mongodb.core.query.Update()
                .set("firstFailedLoginAt", Instant.now().minus(Duration.ofMinutes(16))), User.class);

        assertThat(login("mario@example.com", "Wrong-password1").getResponse().getStatus()).isEqualTo(401);
        User user = mongo.findOne(new Query(), User.class);
        assertThat(user.getLockedUntil()).isNull();
        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
    }

    @Test
    void emailUniquenessIsEnforcedByTheDatabase() {
        User a = new User();
        a.setEmail("dup@example.com");
        a.setRole(Role.CLIENTE);
        mongo.insert(a);
        User b = new User();
        b.setEmail("dup@example.com");
        b.setRole(Role.CLIENTE);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> mongo.insert(b))
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    }

    @Test
    void refreshTokensCollectionHasTtlAndUniqueHashIndexes() {
        List<IndexInfo> indexes = mongo.indexOps(RefreshToken.class).getIndexInfo();
        assertThat(indexes).anySatisfy(i -> {
            assertThat(i.getIndexFields()).extracting(f -> f.getKey()).containsExactly("expiresAt");
            assertThat(i.getExpireAfter()).isPresent().hasValue(Duration.ZERO);
        });
        assertThat(indexes).anySatisfy(i -> {
            assertThat(i.getIndexFields()).extracting(f -> f.getKey()).containsExactly("tokenHash");
            assertThat(i.isUnique()).isTrue();
        });
    }

    private String encode(String sub, String role, String issuer, Instant iat, Instant exp) {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).subject(sub).claim("role", role)
                .issuedAt(iat).expiresAt(exp).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();
    }
}
