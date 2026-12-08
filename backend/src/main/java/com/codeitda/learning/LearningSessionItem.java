package com.codeitda.learning;

import com.codeitda.quiz.QuizQuestion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
public class LearningSessionItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private LearningSession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private QuizQuestion question;

    @Column(name = "item_number", nullable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QuestionSource source;

    private Integer selectedOptionNumber;
    private Boolean correct;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant answeredAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant nextReviewAt;

    protected LearningSessionItem() {
    }

    LearningSessionItem(LearningSession session, QuizQuestion question, int position, QuestionSource source) {
        this.session = session;
        this.question = question;
        this.position = position;
        this.source = source;
    }

    void answer(int optionNumber, boolean correct, Instant answeredAt, Instant nextReviewAt) {
        this.selectedOptionNumber = optionNumber;
        this.correct = correct;
        this.answeredAt = answeredAt;
        this.nextReviewAt = nextReviewAt;
    }

    boolean isAnswered() { return answeredAt != null; }
    QuizQuestion getQuestion() { return question; }
    int getPosition() { return position; }
    QuestionSource getSource() { return source; }
    Integer getSelectedOptionNumber() { return selectedOptionNumber; }
    boolean isCorrect() { return Boolean.TRUE.equals(correct); }
    Instant getAnsweredAt() { return answeredAt; }
    Instant getNextReviewAt() { return nextReviewAt; }
}
