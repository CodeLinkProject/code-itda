package com.codeitda.auth;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    java.util.Optional<RefreshToken> findByTokenHash(String tokenHash);
}
