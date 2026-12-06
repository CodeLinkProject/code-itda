package com.codeitda.auth;

import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class AuthTokenService {
    private final JwtEncoder encoder;
    private final boolean secure;
    public AuthTokenService(JwtEncoder encoder,@Value("${auth.cookie-secure:false}") boolean secure) {
        this.encoder=encoder; this.secure=secure;
    }
    public Map<String,?> issued(SessionService.Issued issued,HttpServletResponse response) {
        Instant now=Instant.now();
        var session=issued.session();
        var claims=JwtClaimsSet.builder().issuer("code-itda").subject(session.getMemberId().toString())
            .claim("sid",session.getSessionKey()).issuedAt(now).expiresAt(now.plusSeconds(900)).build();
        String token=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(
            org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build(),claims)).getTokenValue();
        establish(issued,response);
        return Map.of("data",Map.of("accessToken",token,"tokenType","Bearer","expiresIn",900));
    }
    public void establish(SessionService.Issued issued,HttpServletResponse response) {
        refreshCookie(response,issued.refreshToken(),Duration.between(Instant.now(),issued.session().getExpiresAt()));
    }
    public void clear(HttpServletResponse response) { refreshCookie(response,"",Duration.ZERO); }
    private void refreshCookie(HttpServletResponse response,String value,Duration age) {
        response.addHeader("Set-Cookie",ResponseCookie.from("codeitda_refresh",value).httpOnly(true)
            .secure(secure).sameSite("Strict").path("/api/v1/auth").maxAge(age).build().toString());
    }
}
