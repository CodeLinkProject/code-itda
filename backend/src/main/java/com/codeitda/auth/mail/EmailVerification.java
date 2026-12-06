package com.codeitda.auth.mail;

import jakarta.persistence.*;
import java.time.Instant;

@Entity @Table(name="member_email_verifications")
public class EmailVerification {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(name="member_id",nullable=false,unique=true) Long memberId;
    @Column(nullable=false,length=254) String email;
    @Column(name="verified_at",nullable=false) Instant verifiedAt;
    protected EmailVerification() {}
    EmailVerification(Long memberId,String email) { this.memberId=memberId; this.email=email; this.verifiedAt=Instant.now(); }
    void verify(String email) { this.email=email; this.verifiedAt=Instant.now(); }
}
