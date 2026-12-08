package com.codeitda.learning;

import java.time.Instant;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class LearningHistoryService {
    private final LearningAttemptRepository attempts;

    LearningHistoryService(LearningAttemptRepository attempts) {
        this.attempts = attempts;
    }

    /** Internal statistics contract. Pass the authenticated member's ID and a UTC half-open interval. */
    public Slice<Attempt> attempts(long memberId, Instant fromInclusive, Instant toExclusive, PageRequest page) {
        if (memberId <= 0 || !fromInclusive.isBefore(toExclusive) || page.getSort().isSorted() || page.getPageSize() > 500) {
            throw new IllegalArgumentException("Expected member ID, nonempty time range and unsorted page of up to 500");
        }
        return attempts.findAttempts(memberId, fromInclusive, toExclusive, page)
            .map(row -> new Attempt(row.getQuestionId(), row.getConceptCode(), row.getAnsweredAt(), row.getCorrect(),
                row.getSource(), row.getNextReviewAt()));
    }

    public java.util.List<ConceptCount> counts(long memberId, String subjectCode, Instant from, Instant to) {
        return attempts.countByConcept(memberId, subjectCode, from, to).stream()
            .map(row -> new ConceptCount(row.getConceptCode(), row.getCorrect(), row.getTotal())).toList();
    }

    public record ConceptCount(String conceptCode, boolean correct, long total) {}

    public record Attempt(
        long questionId, String conceptCode, Instant answeredAt, boolean correct, QuestionSource source, Instant nextReviewAt
    ) {
    }
}
