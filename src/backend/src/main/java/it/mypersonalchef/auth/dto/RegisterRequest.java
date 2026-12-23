package it.mypersonalchef.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import it.mypersonalchef.auth.validation.MaxUtf8Bytes;
import it.mypersonalchef.auth.validation.ValidRegisterRequest;
import it.mypersonalchef.user.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@ValidRegisterRequest
public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) @Schema(example = "mario.rossi@example.com") String email,
        @NotBlank
        @Size(min = 10, max = 72, message = "must be between 10 and 72 characters")
        @MaxUtf8Bytes(72)
        @Pattern(regexp = "(?s)^(?=.*\\p{L})(?=.*\\d).*$", message = "must contain at least one letter and one digit")
        @Schema(description = "Min 10 characters, at least one letter and one digit", format = "password")
        String password,
        @NotBlank @Size(max = 80) String firstName,
        @NotBlank @Size(max = 80) String lastName,
        @NotNull @Schema(description = "CLIENTE or CHEF (ADMIN is rejected)", allowableValues = {"CLIENTE", "CHEF"})
        Role role,
        @NotNull @AssertTrue(message = "the privacy policy must be accepted") Boolean privacyAccepted,
        @Valid @Schema(description = "Required when role is CHEF, forbidden when CLIENTE") ChefProfileRequest chefProfile) {

    /** Normalizes the email (trim + lower case) before validation runs. */
    public RegisterRequest {
        if (email != null) {
            email = email.trim().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Never include the password in logs. */
    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", role=" + role + "]";
    }
}
