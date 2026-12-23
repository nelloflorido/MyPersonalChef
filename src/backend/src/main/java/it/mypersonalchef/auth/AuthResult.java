package it.mypersonalchef.auth;

import it.mypersonalchef.auth.dto.AuthResponse;
import java.time.Duration;

/** Service output: JSON body plus the raw refresh token that the controller puts in the cookie. */
public record AuthResult(AuthResponse body, String refreshToken, Duration refreshTtl) {
}
