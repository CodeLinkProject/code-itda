package com.codeitda.auth;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.List;
import java.time.Instant;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface AuthSessionRepository extends JpaRepository<AuthSession, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuthSession s where s.id = :id")
    Optional<AuthSession> findLocked(@Param("id") Long id);
    Optional<AuthSession> findBySessionKey(String sessionKey);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuthSession s where s.sessionKey = :key")
    Optional<AuthSession> findLockedBySessionKey(@Param("key") String key);
    @Modifying
    @Query("update AuthSession s set s.revokedAt = :now where s.memberId = :memberId and s.revokedAt is null")
    int revokeAll(@Param("memberId") long memberId, @Param("now") Instant now);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuthSession s where s.expiresAt <= :cutoff order by s.expiresAt, s.id")
    List<AuthSession> findExpiredForCleanup(@Param("cutoff") Instant cutoff, org.springframework.data.domain.Pageable page);
}
