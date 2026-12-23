package it.mypersonalchef.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ChefProfileRequest(
        @NotBlank @Size(max = 100) @Schema(example = "Chef Mario") String displayName,
        @NotBlank @Size(max = 100) @Schema(example = "Milano") String city,
        @Size(max = 2000) String bio,
        @Size(max = 10) List<@NotBlank @Size(max = 50) String> cuisines) {
}
