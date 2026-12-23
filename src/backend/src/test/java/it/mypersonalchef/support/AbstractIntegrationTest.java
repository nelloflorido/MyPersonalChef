package it.mypersonalchef.support;

import it.mypersonalchef.auth.RefreshToken;
import it.mypersonalchef.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.mongodb.MongoDBContainer;

/**
 * Base class: real Spring context against a MongoDB Testcontainer shared by all integration tests
 * (singleton container, started once per JVM). Rate limiting is off unless a subclass turns it on.
 */
@SpringBootTest(properties = "app.rate-limit.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AbstractIntegrationTest.FastPasswordEncoderConfig.class)
public abstract class AbstractIntegrationTest {

    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");

    static {
        MONGO.start();
    }

    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.mongodb.uri", () -> MONGO.getReplicaSetUrl("mypersonalchef_test"));
    }

    /** bcrypt cost 4 instead of 12 so the suite stays fast; production code is untouched. */
    @TestConfiguration
    static class FastPasswordEncoderConfig {
        @Bean
        @Primary
        PasswordEncoder fastPasswordEncoder() {
            return TestFixtures.fastEncoder();
        }
    }

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected MongoTemplate mongo;

    @BeforeEach
    void cleanDatabase() {
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), User.class);
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), RefreshToken.class);
    }
}
