package it.mypersonalchef.auth.dto;

import it.mypersonalchef.auth.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(max = 254) String email,
        @NotBlank @Size(max = 72) @MaxUtf8Bytes(72) String password) {

    /** Normalizes the email (trim + lower case). */
    public LoginRequest {
        if (email != null) {
            email = email.trim().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Never include the password in logs. */
    @Override
    public String toString() {
        return "LoginRequest[email=" + email + "]";
    }
}
