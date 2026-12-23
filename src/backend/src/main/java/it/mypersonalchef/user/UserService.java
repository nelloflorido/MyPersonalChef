package it.mypersonalchef.user;

import it.mypersonalchef.common.ApiException;
import it.mypersonalchef.user.dto.UserResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    public UserResponse getById(String id) {
        return users.findById(id)
                .filter(User::isEnabled)
                .map(UserMapper::toResponse)
                // Valid token for a user that no longer exists or has been disabled.
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Unauthorized",
                        "Authentication is required."));
    }
}
