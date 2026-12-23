package it.mypersonalchef.config;

import it.mypersonalchef.user.Role;
import it.mypersonalchef.user.User;
import it.mypersonalchef.user.UserRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Creates the admin user in dev only, from ADMIN_EMAIL / ADMIN_PASSWORD. No-op if missing. */
@Configuration
@Profile("dev")
public class DevAdminSeeder {

    private static final Logger log = LoggerFactory.getLogger(DevAdminSeeder.class);

    @Bean
    CommandLineRunner seedAdmin(UserRepository users, PasswordEncoder encoder,
                                @Value("${ADMIN_EMAIL:}") String email,
                                @Value("${ADMIN_PASSWORD:}") String password) {
        return args -> {
            if (email.isBlank() || password.isBlank()) {
                log.info("ADMIN_EMAIL/ADMIN_PASSWORD not set: admin seed skipped");
                return;
            }
            User probe = new User();
            probe.setEmail(email);
            if (users.existsByEmail(probe.getEmail())) {
                return;
            }
            User admin = new User();
            admin.setEmail(email);
            admin.setPasswordHash(encoder.encode(password));
            admin.setRole(Role.ADMIN);
            admin.setFirstName("Admin");
            admin.setLastName("MyPersonalChef");
            admin.setEnabled(true);
            admin.setEmailVerified(true);
            admin.setPrivacyAcceptedAt(Instant.now());
            users.save(admin);
            log.info("Dev admin user created: {}", mask(probe.getEmail()));
        };
    }

    /** Keeps only the first character of the local part, e.g. "a***@example.com". */
    static String mask(String email) {
        int at = email.indexOf('@');
        if (at < 1) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
