package com.codeitda.auth.mail;

import jakarta.persistence.*;
import java.time.Instant;

@Entity @Table(name="account_mail_tokens")
public class AccountMailToken {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(nullable=false,unique=true,length=64) String hash;
    @Column(name="member_id",nullable=false) Long memberId;
    @Column(nullable=false,length=20) String purpose;
    @Column(nullable=false,length=254) String email;
    @Column(name="credential_digest",nullable=false,length=64) String credentialDigest;
    @Column(name="expires_at",nullable=false) Instant expiresAt;
    @Column(nullable=false) boolean consumed;
    protected AccountMailToken() {}
    AccountMailToken(String hash,Long memberId,String purpose,String email,String credentialDigest,Instant expiresAt) {
        this.hash=hash; this.memberId=memberId; this.purpose=purpose; this.email=email;
        this.credentialDigest=credentialDigest; this.expiresAt=expiresAt;
    }
}
