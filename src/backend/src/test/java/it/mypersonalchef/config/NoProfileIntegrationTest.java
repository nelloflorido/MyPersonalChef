package it.mypersonalchef.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import it.mypersonalchef.auth.RefreshCookies;
import it.mypersonalchef.auth.RefreshToken;
import it.mypersonalchef.user.User;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.mongodb.MongoDBContainer;

/**
 * Runs with NO active profile (as in production): indexes must exist, the refresh cookie must be Secure,
 * springdoc must be off, and missing JWT keys must fail the startup.
 */
@SpringBootTest(properties = {"app.rate-limit.enabled=false",
        // Shell independence: inline properties outrank environment variables, so an exported
        // SPRING_PROFILES_ACTIVE / COOKIE_SECURE cannot change what this test verifies.
        "spring.profiles.active=", "COOKIE_SECURE=true"})
@AutoConfigureMockMvc
class NoProfileIntegrationTest {

    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");
    static final String PRIVATE_PEM;
    static final String PUBLIC_PEM;

    static {
        MONGO.start();
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            PRIVATE_PEM = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
            PUBLIC_PEM = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.mongodb.uri", () -> MONGO.getReplicaSetUrl("mypersonalchef_noprofile"));
        registry.add("app.security.jwt.private-key", () -> PRIVATE_PEM);
        registry.add("app.security.jwt.public-key", () -> PUBLIC_PEM);
    }

    @Autowired
    Environment env;
    @Autowired
    MockMvc mvc;
    @Autowired
    MongoTemplate mongo;

    @Test
    void noProfileIsActive() {
        assertThat(env.getActiveProfiles()).isEmpty();
        assertThat(env.getDefaultProfiles()).containsExactly("default");
    }

    @Test
    void indexesExistWithoutDevOrTestProfile() {
        List<IndexInfo> users = mongo.indexOps(User.class).getIndexInfo();
        assertThat(users).anySatisfy(i -> {
            assertThat(i.getIndexFields()).extracting(f -> f.getKey()).containsExactly("email");
            assertThat(i.isUnique()).isTrue();
        });
        List<IndexInfo> tokens = mongo.indexOps(RefreshToken.class).getIndexInfo();
        assertThat(tokens).anySatisfy(i -> {
            assertThat(i.getIndexFields()).extracting(f -> f.getKey()).containsExactly("expiresAt");
            assertThat(i.getExpireAfter()).isPresent().hasValue(Duration.ZERO);
        });
        assertThat(tokens).anySatisfy(i -> {
            assertThat(i.getIndexFields()).extracting(f -> f.getKey()).containsExactly("tokenHash");
            assertThat(i.isUnique()).isTrue();
        });
    }

    @Test
    void refreshCookieIsSecureByDefault() throws Exception {
        String setCookie = mvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).contains("Secure", "HttpOnly", "SameSite=Strict");
    }

    @Test
    void apiDocsAndSwaggerUiAreNotExposed() throws Exception {
        for (String path : List.of("/v3/api-docs", "/swagger-ui.html", "/swagger-ui/index.html")) {
            int status = mvc.perform(get(path)).andReturn().getResponse().getStatus();
            assertThat(status).as(path).isIn(401, 404);
        }
    }

    @Test
    void insecureRefreshCookieOutsideDevAndTestFailsTheStartup() {
        AppProperties props = new AppProperties("2026-01",
                new AppProperties.Security(null, new AppProperties.Refresh(Duration.ofDays(7), false), null, null),
                null);
        for (String profile : new String[] {null, "prod"}) {
            MockEnvironment environment = new MockEnvironment();
            if (profile != null) {
                environment.setActiveProfiles(profile);
            }
            assertThatThrownBy(() -> new RefreshCookies(props, environment))
                    .isInstanceOf(IllegalStateException.class);
        }
        for (String profile : new String[] {"dev", "test"}) {
            MockEnvironment environment = new MockEnvironment();
            environment.setActiveProfiles(profile);
            assertThat(new RefreshCookies(props, environment).clear()).doesNotContain("Secure");
        }
        AppProperties secure = new AppProperties("2026-01",
                new AppProperties.Security(null, new AppProperties.Refresh(Duration.ofDays(7), true), null, null),
                null);
        assertThat(new RefreshCookies(secure, new MockEnvironment()).clear()).contains("Secure");
    }

    @Test
    void missingJwtKeysOutsideDevAndTestFailTheStartup() {
        AppProperties props = new AppProperties("2026-01",
                new AppProperties.Security(new AppProperties.Jwt("mypersonalchef", "", "", Duration.ofMinutes(15)),
                        null, null, null), null);
        for (String profile : new String[] {null, "prod"}) {
            MockEnvironment environment = new MockEnvironment();
            if (profile != null) {
                environment.setActiveProfiles(profile);
            }
            assertThatThrownBy(() -> new JwtConfig().rsaKey(props, environment))
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
