package com.codeitda.auth.mail;

import com.codeitda.auth.AuthTokenService;
import com.codeitda.global.ApiException;
import com.codeitda.member.MemberService;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class AccountMailController {
    private final AccountMailService service;
    private final AccountMailDelivery delivery;
    private final MailRequestLimiter limits;
    private final MemberService members;
    private final AuthTokenService auth;
    public AccountMailController(AccountMailService service,AccountMailDelivery delivery,MailRequestLimiter limits,MemberService members,AuthTokenService auth) {
        this.service=service; this.delivery=delivery; this.limits=limits; this.members=members; this.auth=auth;
    }
    public record Email(@NotBlank @jakarta.validation.constraints.Email @Size(max=254) String email) {}
    public record Token(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String token) {
        @Override public String toString() { return "Token[redacted]"; }
    }
    public record Reset(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{43}") String token,
            @NotBlank @Size(min=10,max=64) @Pattern(regexp="[ -~]+") String newPassword) {
        @Override public String toString() { return "Reset[redacted]"; }
    }
    @GetMapping("/auth/mail/status") public Map<String,?> mailStatus() {
        return Map.of("data",Map.of("enabled",delivery.enabled(),"mode",delivery.mode()));
    }
    @GetMapping("/members/me/email-verification") public Map<String,?> status(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("data",service.status(Long.parseLong(jwt.getSubject())));
    }
    @PostMapping("/members/me/email-verification/request") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestVerification(@AuthenticationPrincipal Jwt jwt,HttpServletRequest request) {
        delivery.requireEnabled(); long id=Long.parseLong(jwt.getSubject());
        limits.acquire(request.getRemoteAddr(),members.get(id).getEmail(),"VERIFY_EMAIL");
        service.requestVerification(id);
    }
    @PostMapping("/auth/email-verification/confirm") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verify(@Valid @RequestBody Token request) { service.verify(request.token()); }
    @PostMapping("/auth/password-reset/request") @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String,?> requestReset(@Valid @RequestBody Email request,HttpServletRequest http) {
        delivery.requireEnabled(); String email=MemberService.normalizeEmail(request.email());
        limits.acquire(http.getRemoteAddr(),email,"RESET_PASSWORD");
        try { service.requestReset(email); }
        catch(ApiException ex) { if(!ex.code.equals("MAIL_DELIVERY_FAILED")) throw ex; }
        // Same response for unknown accounts and delivery failures; never return token or account existence.
        return Map.of("data",Map.of("message","가입된 이메일이면 재설정 링크가 발송됩니다. 메일함을 확인해주세요."));
    }
    @PostMapping("/auth/password-reset/confirm") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody Reset request,HttpServletResponse response) {
        service.reset(request.token(),request.newPassword()); auth.clear(response);
    }
}
