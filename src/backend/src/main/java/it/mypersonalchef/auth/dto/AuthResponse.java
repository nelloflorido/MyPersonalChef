package it.mypersonalchef.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import it.mypersonalchef.user.dto.UserResponse;

public record AuthResponse(
        String accessToken,
        @Schema(example = "Bearer") String tokenType,
        @Schema(description = "Access token lifetime in seconds", example = "900") long expiresIn,
        UserResponse user) {
}
