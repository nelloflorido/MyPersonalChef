package it.mypersonalchef.auth;

import it.mypersonalchef.common.ApiException;
import org.springframework.http.HttpStatus;

/** Same message for unknown email and wrong password, to avoid user enumeration. */
public class InvalidCredentialsException extends ApiException {

    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "Unauthorized", "Invalid email or password.");
    }
}
