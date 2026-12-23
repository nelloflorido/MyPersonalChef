package it.mypersonalchef.auth;

import it.mypersonalchef.common.ApiException;
import org.springframework.http.HttpStatus;

public class EmailAlreadyRegisteredException extends ApiException {

    public EmailAlreadyRegisteredException() {
        super(HttpStatus.CONFLICT, "Conflict", "An account with this email already exists.");
    }
}
