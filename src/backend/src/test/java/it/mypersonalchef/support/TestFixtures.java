package it.mypersonalchef.support;

import it.mypersonalchef.auth.dto.ChefProfileRequest;
import it.mypersonalchef.auth.dto.RegisterRequest;
import it.mypersonalchef.config.AppProperties;
import it.mypersonalchef.user.Role;
import java.time.Duration;
import java.util.List;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Shared builders for tests. */
public final class TestFixtures {

    public static final String VALID_PASSWORD = "Password123x";

    private TestFixtures() {
    }

    public static AppProperties props() {
        return new AppProperties("2026-01",
                new AppProperties.Security(
                        new AppProperties.Jwt("mypersonalchef", null, null, Duration.ofMinutes(15)),
                        new AppProperties.Refresh(Duration.ofDays(7), false),
                        new AppProperties.Login(5, Duration.ofMinutes(15), Duration.ofMinutes(15)),
                        new AppProperties.Cors(List.of("http://localhost:4200"))),
                new AppProperties.RateLimit(false, 10, Duration.ofMinutes(1)));
    }

    /** Same {bcrypt} format as production but with the minimum cost so tests are fast. */
    public static PasswordEncoder fastEncoder() {
        return new DelegatingPasswordEncoder("bcrypt", java.util.Map.of("bcrypt", new BCryptPasswordEncoder(4)));
    }

    public static ChefProfileRequest chefProfile() {
        return new ChefProfileRequest("  Chef Mario ", " Milano ", " bio ", List.of(" italiana ", "pesce"));
    }

    public static RegisterRequest client(String email) {
        return new RegisterRequest(email, VALID_PASSWORD, " Mario ", " Rossi ", Role.CLIENTE, true, null);
    }

    public static RegisterRequest chef(String email) {
        return new RegisterRequest(email, VALID_PASSWORD, "Luigi", "Verdi", Role.CHEF, true, chefProfile());
    }
}
