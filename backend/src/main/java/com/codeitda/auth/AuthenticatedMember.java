package com.codeitda.auth;

import com.codeitda.global.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

public final class AuthenticatedMember {
    private AuthenticatedMember() {}

    public static long id(Jwt jwt) {
        if (jwt != null && jwt.getSubject() != null) {
            try {
                long id = Long.parseLong(jwt.getSubject());
                if (id > 0) return id;
            } catch (NumberFormatException ignored) {
                // A valid service member has a positive numeric subject.
            }
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "MEMBER_REQUIRED", "?? ???? ???? ???.");
    }
}
