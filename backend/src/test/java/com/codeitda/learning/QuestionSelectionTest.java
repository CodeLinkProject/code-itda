package com.codeitda.learning;

import static org.assertj.core.api.Assertions.assertThat;

import com.codeitda.learning.QuestionSelection.AssignedQuestion;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class QuestionSelectionTest {
    @Test
    void interleavesFortyPercentReviewsWithoutChangingTheirOrder() {
        var selected = QuestionSelection.select(10, SessionMode.MIXED, ids(1, 10), ids(20, 25));

        assertThat(selected).hasSize(10);
        assertThat(selected).extracting(AssignedQuestion::questionId).doesNotHaveDuplicates();
        assertThat(selected.stream().filter(item -> item.source() == QuestionSource.REVIEW).toList())
            .extracting(AssignedQuestion::questionId).containsExactly(20L, 21L, 22L, 23L);
        assertThat(selected.get(0).source()).isEqualTo(QuestionSource.NEW);
        assertThat(selected.get(2).source()).isEqualTo(QuestionSource.REVIEW);
    }

    @Test
    void fillsMissingReviewSlotsWithNewQuestions() {
        var selected = QuestionSelection.select(5, SessionMode.MIXED, ids(1, 10), List.of(20L));

        assertThat(selected).extracting(AssignedQuestion::questionId).containsExactly(1L, 2L, 3L, 4L, 20L);
    }

    @Test
    void fillsMissingNewSlotsWithDueReviews() {
        var selected = QuestionSelection.select(5, SessionMode.MIXED, List.of(1L), ids(20, 26));

        assertThat(selected).extracting(AssignedQuestion::questionId).containsExactly(1L, 20L, 21L, 22L, 23L);
    }

    @Test
    void returnsPartialOrEmptySessionsDependingOnAvailability() {
        assertThat(QuestionSelection.select(5, SessionMode.MIXED, List.of(1L), List.of(2L))).hasSize(2);
        assertThat(QuestionSelection.select(5, SessionMode.MIXED, List.of(), List.of())).isEmpty();
        assertThat(QuestionSelection.select(5, SessionMode.MIXED, ids(1, 8), List.of())).hasSize(5);
        assertThat(QuestionSelection.select(5, SessionMode.MIXED, List.of(), ids(1, 8))).hasSize(5);
    }

    @Test
    void reviewOnlyNeverUsesNewQuestions() {
        assertThat(QuestionSelection.select(5, SessionMode.REVIEW_ONLY, ids(1, 8), ids(20, 22)))
            .extracting(AssignedQuestion::questionId).containsExactly(20L, 21L);
        assertThat(QuestionSelection.select(5, SessionMode.REVIEW_ONLY, ids(1, 8), List.of())).isEmpty();
    }

    private static List<Long> ids(long start, long end) {
        return LongStream.range(start, end).boxed().toList();
    }
}
