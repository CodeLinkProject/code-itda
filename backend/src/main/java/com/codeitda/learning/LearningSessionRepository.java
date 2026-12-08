package com.codeitda.learning;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface LearningSessionRepository extends JpaRepository<LearningSession, Long> {
    @EntityGraph(attributePaths = "items")
    Optional<LearningSession> findByIdAndMemberId(long id, long memberId);

    @EntityGraph(attributePaths = "items")
    Optional<LearningSession> findByMemberIdAndStatus(long memberId, SessionStatus status);

    @Query("select s.id from LearningSession s where s.memberId = :memberId and s.status = :status")
    Optional<Long> findIdByMemberIdAndStatus(long memberId, SessionStatus status);
}
