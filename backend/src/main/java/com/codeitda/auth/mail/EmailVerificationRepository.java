package com.codeitda.auth.mail;

import org.springframework.data.jpa.repository.JpaRepository;
public interface EmailVerificationRepository extends JpaRepository<EmailVerification,Long> {
    java.util.Optional<EmailVerification> findByMemberId(long memberId);
}
