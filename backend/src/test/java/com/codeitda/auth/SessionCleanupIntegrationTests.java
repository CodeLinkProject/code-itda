package com.codeitda.auth;

import com.codeitda.member.MemberService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:cleanup;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
    "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop",
    "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
    "auth.session-cleanup.enabled=false", "auth.session-cleanup.batch-size=2"
})
@Sql(statements = "ALTER TABLE refresh_tokens ADD CONSTRAINT IF NOT EXISTS fk_cleanup_tokens FOREIGN KEY (session_id) REFERENCES auth_sessions(id)")
class SessionCleanupIntegrationTests {
    @Autowired MemberService members;
    @Autowired SessionService sessions;
    @Autowired SessionCleanupService cleanup;
    @Autowired EntityManager entityManager;
    @Autowired TransactionTemplate transactions;
    @Autowired JdbcTemplate jdbc;

    SessionService.Issued session() {
        var member = members.register(UUID.randomUUID() + "@example.com", "StrongPassword123!", "test");
        return sessions.create(member.getId());
    }
    void expire(SessionService.Issued issued) {
        transactions.executeWithoutResult(status -> entityManager.createQuery("update AuthSession s set s.expiresAt = :at where s.id = :id")
            .setParameter("at", Instant.now().minusSeconds(60)).setParameter("id", issued.session().getId()).executeUpdate());
    }
    int tokenCount(SessionService.Issued issued) {
        return jdbc.queryForObject("select count(*) from refresh_tokens where session_id = ?", Integer.class, issued.session().getId());
    }

    @Test void deletesExpiredTokensBeforeSessionsAndPreservesLiveAndRevokedUnexpiredRecords() {
        var expired = session();
        var expiredRotated = sessions.rotate(expired.refreshToken());
        assertNotNull(expiredRotated);
        assertEquals(2, tokenCount(expired));
        expire(expired);
        var active = session();
        var revoked = session();
        assertNotNull(sessions.rotate(revoked.refreshToken()));
        sessions.logout(revoked.refreshToken());
        assertEquals(2, tokenCount(revoked));

        assertEquals(1, cleanup.purgeExpired());
        assertEquals(0, tokenCount(expired));
        assertEquals(0, jdbc.queryForObject("select count(*) from auth_sessions where id = ?", Integer.class, expired.session().getId()));
        assertNull(sessions.rotate(expiredRotated.refreshToken()));
        assertTrue(sessions.active(active.session().getSessionKey(), active.session().getMemberId().toString()));
        assertFalse(sessions.active(revoked.session().getSessionKey(), revoked.session().getMemberId().toString()));
        assertEquals(2, tokenCount(revoked));
        assertEquals(0, cleanup.purgeExpired());
        expire(revoked);
        assertEquals(1, cleanup.purgeExpired());
        assertEquals(0, tokenCount(revoked));
    }

    @Test void cleanupUsesBoundedBatchesAndCanBeRepeated() {
        for (int i = 0; i < 5; i++) expire(session());
        assertEquals(2, cleanup.purgeExpired());
        assertEquals(2, cleanup.purgeExpired());
        assertEquals(1, cleanup.purgeExpired());
        assertEquals(0, cleanup.purgeExpired());
    }
}
