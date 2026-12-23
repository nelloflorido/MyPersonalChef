package it.mypersonalchef.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import it.mypersonalchef.user.ChefProfileStatus;
import java.util.List;

public record ChefProfileResponse(
        @Schema(example = "Chef Mario") String displayName,
        @Schema(example = "Milano") String city,
        String bio,
        List<String> cuisines,
        ChefProfileStatus status) {
}
