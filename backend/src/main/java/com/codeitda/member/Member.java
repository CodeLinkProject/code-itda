package com.codeitda.member;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "members", uniqueConstraints = @UniqueConstraint(name = "uk_members_email", columnNames = "email"))
public class Member {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 254)
    private String email;
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;
    @Column(nullable = false, length = 30)
    private String nickname;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    protected Member() {}
    public Member(String email, String passwordHash, String nickname) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.nickname = nickname;
        this.createdAt = Instant.now();
    }
    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getNickname() { return nickname; }
    public Instant getCreatedAt() { return createdAt; }
    public void changeNickname(String nickname) { this.nickname = nickname; }
    public void changePasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
}
