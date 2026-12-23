package it.mypersonalchef.user;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import it.mypersonalchef.user.dto.UserResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@Tag(name = "Users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    @Operation(summary = "Current authenticated user")
    @ApiResponse(responseCode = "200", description = "The current user")
    @ApiResponse(responseCode = "401", description = "Missing, invalid or expired access token")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return userService.getById(jwt.getSubject());
    }
}
