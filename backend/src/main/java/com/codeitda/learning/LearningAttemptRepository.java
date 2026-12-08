package com.codeitda.learning;

import java.time.Instant;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;

interface LearningAttemptRepository extends Repository<LearningSessionItem, Long> {
    @Query("""
        select i.question.id as questionId, i.question.conceptCode as conceptCode, i.answeredAt as answeredAt,
               i.correct as correct, i.source as source, i.nextReviewAt as nextReviewAt
        from LearningSessionItem i
        where i.session.memberId = :memberId and i.answeredAt >= :fromInclusive and i.answeredAt < :toExclusive
        order by i.answeredAt, i.id
        """)
    Slice<AttemptRow> findAttempts(long memberId, Instant fromInclusive, Instant toExclusive, Pageable page);

    interface AttemptRow {
        long getQuestionId();
        String getConceptCode();
        Instant getAnsweredAt();
        boolean getCorrect();
        QuestionSource getSource();
        Instant getNextReviewAt();
    }
}
