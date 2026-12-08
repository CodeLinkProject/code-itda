package com.codeitda.learning;

import java.util.ArrayList;
import java.util.List;

final class QuestionSelection {
    private QuestionSelection() {
    }

    // Inputs are unique, disjoint lists. Reviews are sorted by earliest due date.
    // New questions are shuffled by the caller.
    static List<AssignedQuestion> select(
        int count, SessionMode mode, List<Long> newQuestions, List<Long> dueQuestions
    ) {
        if (mode == SessionMode.REVIEW_ONLY) {
            return dueQuestions.stream().limit(count).map(id -> new AssignedQuestion(id, QuestionSource.REVIEW)).toList();
        }

        int reviewCount = Math.min(dueQuestions.size(), count * LearningPolicy.REVIEW_PERCENT / 100);
        int newCount = Math.min(newQuestions.size(), count - reviewCount);
        reviewCount = Math.min(dueQuestions.size(), count - newCount);

        // Spread review questions throughout the session while preserving their order.
        int total = newCount + reviewCount;
        var selection = new ArrayList<AssignedQuestion>(total);
        int nextNew = 0;
        int nextReview = 0;
        for (int position = 1; position <= total; position++) {
            if (position * reviewCount / total > nextReview) {
                selection.add(new AssignedQuestion(dueQuestions.get(nextReview++), QuestionSource.REVIEW));
            } else {
                selection.add(new AssignedQuestion(newQuestions.get(nextNew++), QuestionSource.NEW));
            }
        }
        return List.copyOf(selection);
    }

    record AssignedQuestion(long questionId, QuestionSource source) {
    }
}
