package it.mypersonalchef.auth;

import it.mypersonalchef.auth.dto.AuthResponse;
import it.mypersonalchef.auth.dto.ChefProfileRequest;
import it.mypersonalchef.auth.dto.LoginRequest;
import it.mypersonalchef.auth.dto.RegisterRequest;
import it.mypersonalchef.common.ApiException;
import it.mypersonalchef.common.TooManyRequestsException;
import it.mypersonalchef.config.AppProperties;
import it.mypersonalchef.user.ChefProfile;
import it.mypersonalchef.user.ChefProfileStatus;
import it.mypersonalchef.user.Role;
import it.mypersonalchef.user.User;
import it.mypersonalchef.user.UserMapper;
import it.mypersonalchef.user.UserRepository;
import it.mypersonalchef.user.dto.UserResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokens;
    private final RefreshTokenService refreshTokens;
    private final LoginAttemptService loginAttempts;
    private final AppProperties props;
    /** Verified against when the email is unknown, so response time does not reveal it. */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, AccessTokenService accessTokens,
                       RefreshTokenService refreshTokens, LoginAttemptService loginAttempts,
                       AppProperties props) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
        this.loginAttempts = loginAttempts;
        this.props = props;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-constant-time");
    }

    public UserResponse register(RegisterRequest request) {
        // Defensive: the class-level validator already rejects ADMIN.
        if (request.role() == Role.ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bad Request", "ADMIN cannot self-register.");
        }
        String email = request.email(); // already trimmed and lower-cased by the DTO
        if (users.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(request.role());
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setEnabled(true);
        user.setPrivacyAcceptedAt(Instant.now());
        user.setTermsVersion(props.termsVersion());
        if (request.role() == Role.CHEF) {
            user.setChefProfile(toChefProfile(request.chefProfile()));
        }
        try {
            user = users.save(user);
        } catch (DuplicateKeyException e) {
            throw new EmailAlreadyRegisteredException(); // concurrent registration with the same email
        }
        log.info("User registered: id={} role={}", user.getId(), user.getRole());
        return UserMapper.toResponse(user);
    }

    public AuthResult login(LoginRequest request, String userAgent) {
        User user = users.findByEmail(request.email()).orElse(null);
        Instant now = Instant.now();

        if (user == null) {
            passwordEncoder.matches(request.password(), dummyHash);
            throw new InvalidCredentialsException();
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            throw new TooManyRequestsException("Too many failed attempts. Please try again later.",
                    Duration.between(now, user.getLockedUntil()));
        }
        // Atomic reservation BEFORE the slow bcrypt comparison: parallel requests cannot bypass the lock.
        LoginAttemptService.Reservation reservation = loginAttempts.reserveAttempt(user.getId());
        if (!reservation.allowed()) {
            throw new TooManyRequestsException("Too many failed attempts. Please try again later.",
                    reservation.retryAfter());
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginAttempts.recordFailure(user.getId(), reservation.attempt());
            throw new InvalidCredentialsException();
        }
        if (!user.isEnabled()) {
            loginAttempts.resetAttempts(user.getId());
            throw new AccountDisabledException();
        }

        loginAttempts.recordSuccess(user.getId());

        RefreshTokenService.Issued refresh = refreshTokens.issueNewFamily(user.getId(), userAgent);
        return result(user, refresh);
    }

    public AuthResult refresh(String rawRefreshToken, String userAgent) {
        RefreshTokenService.Rotated rotated = refreshTokens.rotate(rawRefreshToken, userAgent);
        User user = users.findById(rotated.userId()).filter(User::isEnabled).orElse(null);
        if (user == null) {
            refreshTokens.revoke(rotated.issued().rawToken());
            throw new InvalidRefreshTokenException();
        }
        return result(user, rotated.issued());
    }

    public void logout(String rawRefreshToken) {
        refreshTokens.revoke(rawRefreshToken);
    }

    private AuthResult result(User user, RefreshTokenService.Issued refresh) {
        AuthResponse body = new AuthResponse(accessTokens.issue(user), "Bearer",
                accessTokens.expiresInSeconds(), UserMapper.toResponse(user));
        return new AuthResult(body, refresh.rawToken(), refresh.ttl());
    }

    private ChefProfile toChefProfile(ChefProfileRequest request) {
        ChefProfile profile = new ChefProfile();
        profile.setDisplayName(request.displayName().trim());
        profile.setCity(request.city().trim());
        profile.setBio(request.bio() == null ? null : request.bio().trim());
        profile.setCuisines(request.cuisines() == null ? new ArrayList<>()
                : request.cuisines().stream().map(String::trim).toList());
        profile.setStatus(ChefProfileStatus.INCOMPLETE);
        return profile;
    }
}
