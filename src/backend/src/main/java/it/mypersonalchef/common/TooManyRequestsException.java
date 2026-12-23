package it.mypersonalchef.common;

import java.time.Duration;
import org.springframework.http.HttpStatus;

/** 429, optionally with a Retry-After hint. */
public class TooManyRequestsException extends ApiException {

    private final Duration retryAfter;

    public TooManyRequestsException(String detail, Duration retryAfter) {
        super(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests", detail);
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
