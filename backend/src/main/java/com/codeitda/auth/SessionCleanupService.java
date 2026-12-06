package com.codeitda.auth;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionCleanupService {
    private final AuthSessionRepository sessions;
    private final EntityManager entityManager;
    private final int batchSize;
    public SessionCleanupService(AuthSessionRepository sessions, EntityManager entityManager,
        @Value("${auth.session-cleanup.batch-size:500}") int batchSize) {
        if (batchSize < 1) throw new IllegalArgumentException("Session cleanup batch size must be positive");
        this.sessions = sessions;
        this.entityManager = entityManager;
        this.batchSize = batchSize;
    }
    @Transactional
    public int purgeExpired() {
        // Retain revoked sessions and old hashes until the session's original expiry for replay detection.
        var expired = sessions.findExpiredForCleanup(Instant.now(), org.springframework.data.domain.PageRequest.of(0, batchSize));
        if (expired.isEmpty()) return 0;
        var ids = expired.stream().map(AuthSession::getId).toList();
        entityManager.createQuery("delete from RefreshToken t where t.sessionId in :ids")
            .setParameter("ids", ids).executeUpdate();
        entityManager.createQuery("delete from AuthSession s where s.id in :ids")
            .setParameter("ids", ids).executeUpdate();
        return ids.size();
    }
}
