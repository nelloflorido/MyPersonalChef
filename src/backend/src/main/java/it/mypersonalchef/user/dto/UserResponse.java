package it.mypersonalchef.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import it.mypersonalchef.user.Role;
import java.time.Instant;

/** Public view of a user. Never contains the password hash or security fields. */
public record UserResponse(
        String id,
        @Schema(example = "mario.rossi@example.com") String email,
        String firstName,
        String lastName,
        Role role,
        @Schema(description = "Only present for role CHEF", nullable = true) ChefProfileResponse chefProfile,
        Instant createdAt) {
}
