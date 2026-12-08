package com.codeitda.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;

class ReviewPolicyTest {
    private static final Instant ANSWERED_AT = Instant.parse("2026-12-01T23:50:00Z");

    @Test
    void incorrectAnswerResetsStreakAndUsesOneDay() {
        var result = ReviewPolicy.schedule(3, false, ANSWERED_AT);

        assertThat(result.correctStreak()).isZero();
        assertThat(result.dueAt()).isEqualTo(ANSWERED_AT.plus(1, ChronoUnit.DAYS));
    }

    @Test
    void consecutiveCorrectAnswersIncreaseThenCapInterval() {
        long[] expected = {3, 7, 14, 30, 30, 30};
        int streak = 0;
        for (int index = 0; index < expected.length; index++) {
            var result = ReviewPolicy.schedule(streak, true, ANSWERED_AT);
            streak = result.correctStreak();
            assertThat(streak).isEqualTo(Math.min(index + 1, 4));
            assertThat(result.dueAt()).isEqualTo(ANSWERED_AT.plus(expected[index], ChronoUnit.DAYS));
        }
    }
}
