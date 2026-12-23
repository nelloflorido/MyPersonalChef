package it.mypersonalchef.auth;

import it.mypersonalchef.common.ApiException;
import org.springframework.http.HttpStatus;

public class AccountDisabledException extends ApiException {

    public AccountDisabledException() {
        super(HttpStatus.FORBIDDEN, "Forbidden", "This account is disabled.");
    }
}
