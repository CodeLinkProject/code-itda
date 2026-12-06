package com.codeitda.github.oauth;

import com.codeitda.auth.AuthTokenService;
import com.codeitda.auth.SessionService;
import com.codeitda.global.ApiException;
import com.codeitda.member.MemberService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class GitHubOAuthController {
    public record Signup(@NotBlank @Size(min=10,max=64) @Pattern(regexp="[ -~]+") String password,
                         @NotBlank @Size(max=30) String nickname) {}
    public record Unlink(@NotBlank @Size(max=64) @Pattern(regexp="[ -~]+") String currentPassword) {}
    private final GitHubOAuthSettings settings;
    private final GitHubOAuthFlowStore flows;
    private final GitHubOAuthProvider provider;
    private final GitHubIdentityService identities;
    private final MemberService members;
    private final SessionService sessions;
    private final AuthTokenService tokens;
    private final boolean secure;
    public GitHubOAuthController(GitHubOAuthSettings settings,GitHubOAuthFlowStore flows,GitHubOAuthProvider provider,
        GitHubIdentityService identities,MemberService members,SessionService sessions,AuthTokenService tokens,
        @Value("${auth.cookie-secure:false}") boolean secure) {
        this.settings=settings;this.flows=flows;this.provider=provider;this.identities=identities;
        this.members=members;this.sessions=sessions;this.tokens=tokens;this.secure=secure;
    }
    @GetMapping("/auth/github/status")
    public Map<String,?> available() { return Map.of("data",Map.of("enabled",settings.enabled())); }
    @PostMapping("/auth/github/start")
    public Map<String,?> login(@CookieValue(name="codeitda_refresh",required=false) String refresh,HttpServletResponse response) {
        settings.requireEnabled();
        return start(null,sessions.currentSessionId(refresh),response);
    }
    @PostMapping("/members/me/github/authorization")
    public Map<String,?> link(@AuthenticationPrincipal Jwt jwt,HttpServletResponse response) {
        settings.requireEnabled();
        return start(Long.parseLong(jwt.getSubject()),jwt.getClaimAsString("sid"),response);
    }
    private Map<String,?> start(Long memberId,String sessionId,HttpServletResponse response) {
        var started=flows.start(memberId,sessionId);
        cookie(response,"codeitda_github_flow",started.browserToken(),300,"Lax");
        cookie(response,"codeitda_github_enroll","",0,"Strict");
        return Map.of("data",Map.of("authorizationUrl",provider.authorizationUrl(started)));
    }
    @GetMapping("/auth/github/callback")
    public void callback(@RequestParam(required=false) String code,@RequestParam(required=false) String state,
        @RequestParam(required=false) String error,
        @CookieValue(name="codeitda_github_flow",required=false) String browser,HttpServletResponse response) {
        try {
            settings.requireEnabled();
            var pending=flows.consume(state,browser);
            cookie(response,"codeitda_github_flow","",0,"Lax");
            if(error!=null) { redirect(response,"/auth/github/result?error=GITHUB_AUTHORIZATION_DENIED");return; }
            var authorization=provider.exchange(code,pending.verifier());
            if("LINK".equals(pending.mode())) {
                identities.link(pending.memberId(),pending.sessionId(),authorization.profile());
                redirect(response,"/auth/github/result?status=linked");return;
            }
            var login=identities.login(authorization.profile(),pending.sessionId());
            if(login.isPresent()) {
                tokens.establish(login.get(),response);
                redirect(response,"/auth/github/result?status=login");return;
            }
            String email=provider.verifiedEmail(authorization.token());
            if(members.emailExists(email)) {
                redirect(response,"/auth/github/result?error=GITHUB_EXISTING_EMAIL_REQUIRES_LINK");return;
            }
            String ticket=flows.registration(authorization.profile(),MemberService.normalizeEmail(email),pending.sessionId());
            cookie(response,"codeitda_github_enroll",ticket,300,"Strict");
            redirect(response,"/auth/github/register");
        } catch(ApiException ex) {
            // Only controlled error identifiers are redirected; tokens, codes, emails and state are never put in the URL.
            redirect(response,"/auth/github/result?error="+ex.code);
        }
    }
    @GetMapping("/auth/github/registration")
    public Map<String,?> registration(@CookieValue(name="codeitda_github_enroll",required=false) String ticket) {
        var pending=flows.peekRegistration(ticket);
        return Map.of("data",Map.of("email",pending.email(),"githubLogin",pending.profile().login(),"expiresAt",pending.expiresAt()));
    }
    @PostMapping("/auth/github/registration")
    public Map<String,?> register(@CookieValue(name="codeitda_github_enroll",required=false) String ticket,
        @Valid @RequestBody Signup request,HttpServletResponse response) {
        var pending=flows.consumeRegistration(ticket);
        var issued=identities.register(pending,request.password(),request.nickname());
        cookie(response,"codeitda_github_enroll","",0,"Strict");
        response.setStatus(201);
        return tokens.issued(issued,response);
    }
    @GetMapping("/members/me/github")
    public Map<String,?> status(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("data",identities.status(Long.parseLong(jwt.getSubject())));
    }
    @DeleteMapping("/members/me/github")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Unlink request,HttpServletResponse response) {
        identities.unlink(Long.parseLong(jwt.getSubject()),request.currentPassword());
        tokens.clear(response);
    }
    private void cookie(HttpServletResponse response,String name,String value,long seconds,String sameSite) {
        response.addHeader("Set-Cookie",ResponseCookie.from(name,value).httpOnly(true).secure(secure).sameSite(sameSite)
            .path("/api/v1/auth/github").maxAge(Duration.ofSeconds(seconds)).build().toString());
    }
    private void redirect(HttpServletResponse response,String path) {
        response.setStatus(302);response.setHeader("Location",settings.frontend+path);
        response.setHeader("Cache-Control","no-store");
        response.setHeader("Referrer-Policy","no-referrer");
    }
}
