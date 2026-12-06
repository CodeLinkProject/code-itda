package com.codeitda.auth;

import com.codeitda.member.MemberService;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionService {
    public record Issued(AuthSession session, String refreshToken) {}
    private final AuthSessionRepository sessions;
    private final RefreshTokenRepository tokens;
    private final MemberService members;
    private final SecureRandom random = new SecureRandom();

    public SessionService(AuthSessionRepository sessions, RefreshTokenRepository tokens, MemberService members) {
        this.sessions = sessions;
        this.tokens = tokens;
        this.members = members;
    }
    @Transactional
    public Issued login(String email, String password, String oldToken) {
        // Share the member lock with password changes so an old password cannot create a session after revocation.
        var member = members.authenticateForSession(email, password);
        logout(oldToken);
        return create(member.getId());
    }
    @Transactional
    public void revokeAll(long memberId) { sessions.revokeAll(memberId, Instant.now()); }
    @Transactional(readOnly = true)
    public String currentSessionId(String rawToken) {
        if(rawToken==null || rawToken.length()>200) return null;
        String currentHash=hash(rawToken);
        var token=tokens.findByTokenHash(currentHash).orElse(null);
        if(token==null) return null;
        return sessions.findById(token.getSessionId()).filter(AuthSession::active).filter(s->s.matches(currentHash))
            .map(AuthSession::getSessionKey).orElse(null);
    }
    @Transactional
    public void logoutById(String sessionId) {
        if(sessionId!=null) sessions.findLockedBySessionKey(sessionId).ifPresent(AuthSession::revoke);
    }
    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    @Transactional
    public Issued create(Long memberId) {
        String token = randomToken();
        String hash = hash(token);
        AuthSession session = sessions.save(new AuthSession(memberId, hash, Instant.now().plusSeconds(604800)));
        tokens.save(new RefreshToken(hash, session.getId()));
        return new Issued(session, token);
    }
    @Transactional
    public Issued rotate(String rawToken) {
        if (rawToken == null || rawToken.length() > 200) return null;
        String oldHash = hash(rawToken);
        RefreshToken old = tokens.findByTokenHash(oldHash).orElse(null);
        if (old == null) return null;
        AuthSession session = sessions.findLocked(old.getSessionId()).orElse(null);
        if (session == null || !session.active()) return null;
        if (!session.matches(oldHash)) {
            // Return normally so revocation commits before the controller sends 401.
            session.revoke();
            return null;
        }
        String token = randomToken();
        String nextHash = hash(token);
        session.rotate(nextHash);
        tokens.save(new RefreshToken(nextHash, session.getId()));
        return new Issued(session, token);
    }
    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.length() > 200) return;
        tokens.findByTokenHash(hash(rawToken)).ifPresent(token ->
            sessions.findLocked(token.getSessionId()).ifPresent(AuthSession::revoke));
    }
    @Transactional(readOnly = true)
    public boolean active(String id, String memberId) {
        if (id == null) return false;
        return sessions.findBySessionKey(id).filter(AuthSession::active)
            .filter(s -> s.getMemberId().toString().equals(memberId)).isPresent();
    }
}
