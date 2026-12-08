package com.codeitda.learning;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

@Repository
class LearningMemberLock {
    private final EntityManager entityManager;

    LearningMemberLock(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    // MySQL acquires an exclusive row lock for both insert and duplicate-key update.
    // Keeping it for the transaction serializes first starts, answer retries and end requests.
    void acquire(long memberId) {
        entityManager.createNativeQuery("""
            INSERT INTO learning_member_lock (member_id) VALUES (:memberId)
            ON DUPLICATE KEY UPDATE member_id = :memberId
            """)
            .setParameter("memberId", memberId)
            .executeUpdate();
    }
}
