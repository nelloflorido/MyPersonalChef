package it.mypersonalchef.auth;

import static it.mypersonalchef.support.TestFixtures.VALID_PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import it.mypersonalchef.auth.dto.LoginRequest;
import it.mypersonalchef.auth.dto.RegisterRequest;
import it.mypersonalchef.common.ApiException;
import it.mypersonalchef.common.TooManyRequestsException;
import it.mypersonalchef.support.TestFixtures;
import it.mypersonalchef.user.ChefProfileStatus;
import it.mypersonalchef.user.Role;
import it.mypersonalchef.user.User;
import it.mypersonalchef.user.UserRepository;
import it.mypersonalchef.user.dto.UserResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

    private UserRepository users;
    private PasswordEncoder encoder;
    private AccessTokenService accessTokens;
    private RefreshTokenService refreshTokens;
    private LoginAttemptService loginAttempts;
    private AuthService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        encoder = spy(TestFixtures.fastEncoder());
        accessTokens = mock(AccessTokenService.class);
        refreshTokens = mock(RefreshTokenService.class);
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) {
                u.setId("u1");
            }
            return u;
        });
        when(accessTokens.issue(any())).thenReturn("access.jwt");
        when(accessTokens.expiresInSeconds()).thenReturn(900L);
        when(refreshTokens.issueNewFamily(anyString(), any()))
                .thenReturn(new RefreshTokenService.Issued("raw-refresh", Duration.ofDays(7)));
        loginAttempts = mock(LoginAttemptService.class);
        when(loginAttempts.reserveAttempt(anyString())).thenReturn(LoginAttemptService.Reservation.allowed(1));
        service = new AuthService(users, encoder, accessTokens, refreshTokens, loginAttempts, TestFixtures.props());
    }

    private User existingUser(String password) {
        User u = new User();
        u.setId("u1");
        u.setEmail("mario@example.com");
        u.setPasswordHash(encoder.encode(password));
        u.setRole(Role.CLIENTE);
        u.setFirstName("Mario");
        u.setLastName("Rossi");
        u.setEnabled(true);
        return u;
    }

    private LoginRequest login(String password) {
        return new LoginRequest("mario@example.com", password);
    }

    // ---------- register ----------

    @Test
    void registersClientWithoutChefProfileAndHashedPassword() {
        UserResponse response = service.register(TestFixtures.client("mario@example.com"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        User user = saved.getValue();
        assertThat(user.getRole()).isEqualTo(Role.CLIENTE);
        assertThat(user.getChefProfile()).isNull();
        assertThat(user.getPasswordHash()).startsWith("{bcrypt}").doesNotContain(VALID_PASSWORD);
        assertThat(encoder.matches(VALID_PASSWORD, user.getPasswordHash())).isTrue();
        assertThat(user.getFirstName()).isEqualTo("Mario");
        assertThat(user.getLastName()).isEqualTo("Rossi");
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.getPrivacyAcceptedAt()).isNotNull();
        assertThat(user.getTermsVersion()).isEqualTo("2026-01");
        assertThat(response.role()).isEqualTo(Role.CLIENTE);
        assertThat(response.chefProfile()).isNull();
    }

    @Test
    void registersChefWithIncompleteProfile() {
        UserResponse response = service.register(TestFixtures.chef("luigi@example.com"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getChefProfile().getStatus()).isEqualTo(ChefProfileStatus.INCOMPLETE);
        assertThat(saved.getValue().getChefProfile().getDisplayName()).isEqualTo("Chef Mario");
        assertThat(saved.getValue().getChefProfile().getCity()).isEqualTo("Milano");
        assertThat(saved.getValue().getChefProfile().getCuisines()).containsExactly("italiana", "pesce");
        assertThat(response.chefProfile().status()).isEqualTo(ChefProfileStatus.INCOMPLETE);
    }

    @Test
    void normalizesEmailOnRegistration() {
        // The record normalizes in the constructor; AuthService normalizes again defensively.
        service.register(TestFixtures.client("  Mario.ROSSI@Example.COM "));

        verify(users).existsByEmail("mario.rossi@example.com");
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("mario.rossi@example.com");
    }

    @Test
    void rejectsDuplicateEmailWith409() {
        when(users.existsByEmail("mario@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(TestFixtures.client("mario@example.com")))
                .isInstanceOf(EmailAlreadyRegisteredException.class)
                .satisfies(e -> assertThat(((EmailAlreadyRegisteredException) e).getStatus().value()).isEqualTo(409));
        verify(users, never()).save(any());
    }

    @Test
    void mapsConcurrentDuplicateKeyTo409() {
        when(users.save(any(User.class))).thenThrow(new DuplicateKeyException("dup"));

        assertThatThrownBy(() -> service.register(TestFixtures.client("mario@example.com")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

    @Test
    void rejectsAdminRole() {
        RegisterRequest admin = new RegisterRequest("a@example.com", VALID_PASSWORD, "A", "B", Role.ADMIN, true, null);

        assertThatThrownBy(() -> service.register(admin))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getStatus().value()).isEqualTo(400));
        verify(users, never()).existsByEmail(any());
        verify(users, never()).save(any());
    }

    // ---------- login ----------

    @Test
    void loginSucceedsResetsCountersAndIssuesTokens() {
        User user = existingUser(VALID_PASSWORD);
        user.setFailedLoginAttempts(3);
        user.setFirstFailedLoginAt(Instant.now().minusSeconds(60));
        when(users.findByEmail("mario@example.com")).thenReturn(Optional.of(user));

        AuthResult result = service.login(login(VALID_PASSWORD), "JUnit");

        assertThat(result.body().accessToken()).isEqualTo("access.jwt");
        assertThat(result.body().tokenType()).isEqualTo("Bearer");
        assertThat(result.body().expiresIn()).isEqualTo(900L);
        assertThat(result.refreshToken()).isEqualTo("raw-refresh");
        verify(loginAttempts).recordSuccess("u1");
        verify(users, never()).save(any());
        verify(refreshTokens).issueNewFamily("u1", "JUnit");
    }

    @Test
    void loginWithWrongPasswordIncrementsCounterAndReturns401() {
        User user = existingUser(VALID_PASSWORD);
        when(users.findByEmail("mario@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login(login("wrong-password1"), null))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(loginAttempts).recordFailure("u1", 1);
        verify(users, never()).save(any());
        verify(refreshTokens, never()).issueNewFamily(any(), any());
    }

    @Test
    void lockedAccountReturns429EvenWithCorrectPasswordAndCountsNothing() {
        User user = existingUser(VALID_PASSWORD);
        user.setLockedUntil(Instant.now().plus(Duration.ofMinutes(10)));
        when(users.findByEmail("mario@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login(login(VALID_PASSWORD), null))
                .isInstanceOf(TooManyRequestsException.class)
                .satisfies(e -> {
                    TooManyRequestsException ex = (TooManyRequestsException) e;
                    assertThat(ex.getStatus().value()).isEqualTo(429);
                    assertThat(ex.getRetryAfter()).isPositive();
                });
        verify(loginAttempts, never()).recordSuccess(any());
        verify(refreshTokens, never()).issueNewFamily(any(), any());
    }

    @Test
    void deniedReservationReturns429WithoutComparingThePassword() {
        User user = existingUser(VALID_PASSWORD);
        when(users.findByEmail("mario@example.com")).thenReturn(Optional.of(user));
        when(loginAttempts.reserveAttempt("u1"))
                .thenReturn(LoginAttemptService.Reservation.denied(Duration.ofMinutes(3)));
        org.mockito.Mockito.clearInvocations(encoder);

        assertThatThrownBy(() -> service.login(login(VALID_PASSWORD), null))
                .isInstanceOf(TooManyRequestsException.class)
                .satisfies(e -> assertThat(((TooManyRequestsException) e).getRetryAfter())
                        .isEqualTo(Duration.ofMinutes(3)));
        verify(encoder, never()).matches(any(), any());
        verify(loginAttempts, never()).recordSuccess(any());
        verify(loginAttempts, never()).recordFailure(any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void expiredLockAllowsLoginAgain() {
        User user = existingUser(VALID_PASSWORD);
        user.setLockedUntil(Instant.now().minusSeconds(1));
        when(users.findByEmail("mario@example.com")).thenReturn(Optional.of(user));

        assertThat(service.login(login(VALID_PASSWORD), null).refreshToken()).isEqualTo("raw-refresh");
        verify(loginAttempts).recordSuccess("u1");
    }

    @Test
    void unknownEmailStillVerifiesAgainstDummyHashAndReturns401() {
        when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("nobody@example.com", "whatever12345"), null))
                .isInstanceOf(InvalidCredentialsException.class);

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(encoder).matches(org.mockito.ArgumentMatchers.eq("whatever12345"), hash.capture());
        assertThat(hash.getValue()).startsWith("{bcrypt}");
        verify(users, never()).save(any());
    }

    @Test
    void disabledAccountWithCorrectPasswordReturns403() {
        User user = existingUser(VALID_PASSWORD);
        user.setEnabled(false);
        when(users.findByEmail("mario@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login(login(VALID_PASSWORD), null))
                .isInstanceOf(AccountDisabledException.class)
                .satisfies(e -> assertThat(((AccountDisabledException) e).getStatus().value()).isEqualTo(403));
        verify(loginAttempts).resetAttempts("u1");
        verify(loginAttempts, never()).recordSuccess(any());
    }

    @Test
    void disabledAccountWithWrongPasswordReturns401NotRevealingState() {
        User user = existingUser(VALID_PASSWORD);
        user.setEnabled(false);
        when(users.findByEmail("mario@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login(login("wrong-password1"), null))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    // ---------- refresh / logout ----------

    @Test
    void refreshRotatesTokenAndIssuesNewAccessToken() {
        User user = existingUser(VALID_PASSWORD);
        when(users.findById("u1")).thenReturn(Optional.of(user));
        when(refreshTokens.rotate("old", "UA")).thenReturn(new RefreshTokenService.Rotated("u1",
                new RefreshTokenService.Issued("new", Duration.ofDays(7))));

        AuthResult result = service.refresh("old", "UA");

        assertThat(result.refreshToken()).isEqualTo("new");
        assertThat(result.body().accessToken()).isEqualTo("access.jwt");
    }

    @Test
    void refreshWithReusedTokenPropagates401() {
        when(refreshTokens.rotate("reused", null)).thenThrow(new InvalidRefreshTokenException());

        assertThatThrownBy(() -> service.refresh("reused", null)).isInstanceOf(InvalidRefreshTokenException.class);
        verify(accessTokens, never()).issue(any());
    }

    @Test
    void refreshForDisabledUserRevokesNewTokenAndReturns401() {
        User user = existingUser(VALID_PASSWORD);
        user.setEnabled(false);
        when(users.findById("u1")).thenReturn(Optional.of(user));
        when(refreshTokens.rotate("old", null)).thenReturn(new RefreshTokenService.Rotated("u1",
                new RefreshTokenService.Issued("new", Duration.ofDays(7))));

        assertThatThrownBy(() -> service.refresh("old", null)).isInstanceOf(InvalidRefreshTokenException.class);
        verify(refreshTokens).revoke("new");
    }

    @Test
    void logoutRevokesTheTokenFamily() {
        service.logout("tok");
        verify(refreshTokens).revoke("tok");
    }
}
