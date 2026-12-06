package com.codeitda.auth;

import com.codeitda.global.ApiException;
import org.springframework.http.HttpStatus;

public class LoginThrottledException extends ApiException {
    public final long retryAfterSeconds;
    public LoginThrottledException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, "LOGIN_RATE_LIMITED", "로그인 시도가 많습니다. 잠시 후 다시 시도해주세요.");
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }
}
