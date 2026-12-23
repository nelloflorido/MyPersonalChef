package it.mypersonalchef.auth;

import it.mypersonalchef.common.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidRefreshTokenException extends ApiException {

    public InvalidRefreshTokenException() {
        super(HttpStatus.UNAUTHORIZED, "Unauthorized", "Session expired or invalid. Please log in again.");
    }
}
