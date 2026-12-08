package com.codeitda.review;

import com.codeitda.quiz.QuizQuestion;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {
    private final ReviewScheduleRepository schedules;

    ReviewService(ReviewScheduleRepository schedules) {
        this.schedules = schedules;
    }

    public List<ScheduledQuestion> schedule(long memberId, String subjectCode) {
        return schedules.findSchedule(memberId, subjectCode).stream()
            .map(row -> new ScheduledQuestion(row.getQuestionId(), row.getDueAt()))
            .toList();
    }

    // The caller holds the member's write lock until both the answer and schedule commit.
    @Transactional(propagation = Propagation.MANDATORY)
    public Instant recordAnswer(long memberId, QuizQuestion question, boolean correct, Instant answeredAt) {
        var schedule = schedules.findByMemberIdAndQuestionId(memberId, question.getId())
            .orElseGet(() -> new ReviewSchedule(memberId, question));
        Instant dueAt = schedule.recordAnswer(correct, answeredAt);
        schedules.save(schedule);
        return dueAt;
    }

    public record ScheduledQuestion(long questionId, Instant dueAt) {
    }
}
