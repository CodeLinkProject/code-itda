package com.codeitda.review;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

public final class ReviewPolicy {
    private static final int INCORRECT_DAYS = 1;
    private static final List<Integer> CORRECT_DAYS = List.of(3, 7, 14, 30);

    private ReviewPolicy() {
    }

    public static NextReview schedule(int correctStreak, boolean correct, Instant answeredAt) {
        if (!correct) {
            return new NextReview(0, answeredAt.plus(INCORRECT_DAYS, ChronoUnit.DAYS));
        }
        int streak = Math.min(correctStreak + 1, CORRECT_DAYS.size());
        return new NextReview(streak, answeredAt.plus(CORRECT_DAYS.get(streak - 1), ChronoUnit.DAYS));
    }

    public record NextReview(int correctStreak, Instant dueAt) {
    }
}
