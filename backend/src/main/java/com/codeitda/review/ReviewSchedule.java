package com.codeitda.review;

import com.codeitda.quiz.QuizQuestion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
public class ReviewSchedule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private long memberId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private QuizQuestion question;

    @Column(nullable = false)
    private int correctStreak;

    @Column(nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant dueAt;

    protected ReviewSchedule() {
    }

    ReviewSchedule(long memberId, QuizQuestion question) {
        this.memberId = memberId;
        this.question = question;
    }

    Instant recordAnswer(boolean correct, Instant answeredAt) {
        var nextReview = ReviewPolicy.schedule(correctStreak, correct, answeredAt);
        correctStreak = nextReview.correctStreak();
        dueAt = nextReview.dueAt();
        return dueAt;
    }
}
