package com.codeitda.member;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/members/me")
public class MemberController {
    public record MemberView(Long memberId, String email, String nickname, Instant createdAt) {}
    public record Profile(@NotBlank @Size(max = 30) String nickname) {}
    public record Password(
        @NotBlank @Size(max = 64) @Pattern(regexp = "[ -~]+") String currentPassword,
        @NotBlank @Size(min = 10, max = 64) @Pattern(regexp = "[ -~]+") String newPassword) {}
    private final MemberService members;
    private final MemberAccountService accounts;
    private final boolean cookieSecure;
    public MemberController(MemberService members, MemberAccountService accounts,
        @Value("${auth.cookie-secure:false}") boolean cookieSecure) {
        this.members = members;
        this.accounts = accounts;
        this.cookieSecure = cookieSecure;
    }
    @PatchMapping
    public Map<String, ?> profile(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Profile request) {
        Member member = members.updateNickname(Long.parseLong(jwt.getSubject()), request.nickname());
        return Map.of("data", new MemberView(
            member.getId(), member.getEmail(), member.getNickname(), member.getCreatedAt()));
    }
    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Password request,
        HttpServletResponse response) {
        accounts.changePassword(Long.parseLong(jwt.getSubject()), request.currentPassword(), request.newPassword());
        response.addHeader("Set-Cookie", ResponseCookie.from("codeitda_refresh", "")
            .httpOnly(true).secure(cookieSecure).sameSite("Strict").path("/api/v1/auth").maxAge(0).build().toString());
    }
}
