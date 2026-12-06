package com.codeitda.auth;

import jakarta.persistence.*;

@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;
    @Column(name = "session_id", nullable = false)
    private Long sessionId;
    protected RefreshToken() {}
    RefreshToken(String hash, Long sessionId) {
        this.tokenHash = hash;
        this.sessionId = sessionId;
    }
    public Long getSessionId() { return sessionId; }
}
