package it.mypersonalchef.user;

import it.mypersonalchef.user.dto.ChefProfileResponse;
import it.mypersonalchef.user.dto.UserResponse;
import java.util.List;

public final class UserMapper {

    private UserMapper() {
    }

    public static UserResponse toResponse(User user) {
        ChefProfile profile = user.getChefProfile();
        ChefProfileResponse chef = profile == null ? null : new ChefProfileResponse(
                profile.getDisplayName(),
                profile.getCity(),
                profile.getBio(),
                profile.getCuisines() == null ? List.of() : List.copyOf(profile.getCuisines()),
                profile.getStatus());
        return new UserResponse(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(),
                user.getRole(), chef, user.getCreatedAt());
    }
}
