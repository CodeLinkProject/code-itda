package com.codeitda.auth;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "auth_sessions")
public class AuthSession {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "session_key", nullable = false, unique = true, length = 36)
    private String sessionKey;
    @Column(name = "member_id", nullable = false)
    private Long memberId;
    @Column(name = "current_hash", nullable = false, length = 64)
    private String currentHash;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected AuthSession() {}
    AuthSession(Long memberId, String hash, Instant expiresAt) {
        this.sessionKey = UUID.randomUUID().toString();
        this.memberId = memberId;
        this.currentHash = hash;
        this.expiresAt = expiresAt;
    }
    public Long getId() { return id; }
    public String getSessionKey() { return sessionKey; }
    public Long getMemberId() { return memberId; }
    public Instant getExpiresAt() { return expiresAt; }
    public boolean active() { return revokedAt == null && expiresAt.isAfter(Instant.now()); }
    public boolean matches(String hash) { return currentHash.equals(hash); }
    public void rotate(String hash) { currentHash = hash; }
    public void revoke() { revokedAt = Instant.now(); }
}
