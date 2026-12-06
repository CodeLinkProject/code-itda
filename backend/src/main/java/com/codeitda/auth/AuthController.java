package com.codeitda.auth;

import com.codeitda.member.Member;
import com.codeitda.member.MemberService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import com.codeitda.global.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class AuthController {
    private final MemberService members;
    private final AuthTokenService authTokens;
    private final SessionService sessions;
    private final LoginAttemptLimiter loginAttempts;
    public AuthController(MemberService members, AuthTokenService authTokens, SessionService sessions, LoginAttemptLimiter loginAttempts) {
        this.members = members;
        this.authTokens = authTokens;
        this.sessions = sessions;
        this.loginAttempts = loginAttempts;
    }
    // ASCII passwords avoid BCrypt's 72-byte truncation boundary.
    public record Signup(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 10, max = 64) @Pattern(regexp = "[ -~]+") String password,
        @NotBlank @Size(max = 30) String nickname) {}
    public record Login(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 64) @Pattern(regexp = "[ -~]+") String password) {}
    public record MemberView(Long memberId, String email, String nickname, Instant createdAt) {
        static MemberView from(Member member) {
            return new MemberView(member.getId(), member.getEmail(), member.getNickname(), member.getCreatedAt());
        }
    }
    @PostMapping("/auth/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, ?> signup(@Valid @RequestBody Signup request) {
        return Map.of("data", MemberView.from(members.register(request.email(), request.password(), request.nickname())));
    }
    @PostMapping("/auth/login")
    public Map<String, ?> login(@Valid @RequestBody Login request,
            @CookieValue(name = "codeitda_refresh", required = false) String oldToken,
            HttpServletRequest servletRequest, HttpServletResponse response) {
        var result = loginAttempts.authenticate(request.email(), servletRequest.getRemoteAddr(),
            () -> sessions.login(request.email(), request.password(), oldToken));
        return issued(result, response);
    }
    @PostMapping("/auth/refresh")
    public Map<String, ?> refresh(
            @CookieValue(name = "codeitda_refresh", required = false) String token,
            HttpServletResponse response) {
        SessionService.Issued result = sessions.rotate(token);
        if (result == null) {
            authTokens.clear(response);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "로그인이 만료되었습니다. 다시 로그인해주세요.");
        }
        return issued(result, response);
    }
    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@CookieValue(name = "codeitda_refresh", required = false) String token,
            HttpServletResponse response) {
        sessions.logout(token);
        authTokens.clear(response);
    }
    private Map<String, ?> issued(SessionService.Issued issued, HttpServletResponse response) {
        return authTokens.issued(issued,response);
    }
    @GetMapping("/members/me")
    public Map<String, ?> me(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("data", MemberView.from(members.get(Long.parseLong(jwt.getSubject()))));
    }
}
