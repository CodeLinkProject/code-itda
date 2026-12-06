package com.codeitda.github.oauth;

import com.codeitda.global.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class GitHubOAuthFlowStore {
    public record Pending(String mode,Long memberId,String sessionId,String verifier,String browserHash,Instant expiresAt) {}
    public record Started(String state,String browserToken,String challenge) {}
    public record Registration(GitHubOAuthProvider.Profile profile,String email,String previousSessionId,Instant expiresAt) {}
    private final Map<String,Pending> states=new HashMap<>();
    private final Map<String,Registration> registrations=new HashMap<>();
    private final Clock clock;
    private final SecureRandom random=new SecureRandom();
    public GitHubOAuthFlowStore() { this(Clock.systemUTC()); }
    GitHubOAuthFlowStore(Clock clock) { this.clock=clock; }
    private String token() { byte[] bytes=new byte[32];random.nextBytes(bytes);return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); }
    static String hash(String value) {
        try { return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    private void prune() {
        Instant now=clock.instant();
        states.values().removeIf(p->!p.expiresAt().isAfter(now));
        registrations.values().removeIf(p->!p.expiresAt().isAfter(now));
    }
    public synchronized Started start(Long memberId,String sessionId) {
        prune();
        if(states.size()>=1000) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,"GITHUB_OAUTH_BUSY","GitHub 로그인 요청이 많습니다. 잠시 후 다시 시도해주세요.");
        String state=token(),browser=token(),verifier=token();
        states.put(hash(state),new Pending(memberId==null?"LOGIN":"LINK",memberId,sessionId,verifier,hash(browser),clock.instant().plusSeconds(300)));
        return new Started(state,browser,hash(verifier));
    }
    public synchronized Pending consume(String state,String browser) {
        prune();
        if(state==null || browser==null || state.length()>100 || browser.length()>100) throw invalid();
        String key=hash(state);
        Pending pending=states.get(key);
        if(pending==null || !MessageDigest.isEqual(pending.browserHash().getBytes(StandardCharsets.US_ASCII),hash(browser).getBytes(StandardCharsets.US_ASCII))) throw invalid();
        states.remove(key);
        return pending;
    }
    public synchronized String registration(GitHubOAuthProvider.Profile profile,String email,String previousSessionId) {
        prune();
        if(registrations.size()>=1000) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,"GITHUB_OAUTH_BUSY","가입 요청이 많습니다. 잠시 후 다시 시도해주세요.");
        String ticket=token();
        registrations.put(hash(ticket),new Registration(profile,email,previousSessionId,clock.instant().plusSeconds(300)));
        return ticket;
    }
    public synchronized Registration peekRegistration(String ticket) {
        prune();
        if(ticket==null || ticket.length()>100) throw invalid();
        Registration registration=registrations.get(hash(ticket));
        if(registration==null) throw invalid();
        return registration;
    }
    public synchronized Registration consumeRegistration(String ticket) {
        Registration registration=peekRegistration(ticket);
        registrations.remove(hash(ticket));
        return registration;
    }
    private static ApiException invalid() { return new ApiException(HttpStatus.BAD_REQUEST,"GITHUB_OAUTH_STATE_INVALID","GitHub 인증 요청이 만료되었거나 브라우저가 일치하지 않습니다. 다시 시작해주세요."); }
}
