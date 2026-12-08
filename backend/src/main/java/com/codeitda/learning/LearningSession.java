package com.codeitda.learning;

import com.codeitda.quiz.QuizQuestion;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
public class LearningSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private long memberId;

    @Column(nullable = false)
    private String subjectCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SessionMode mode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SessionStatus status;

    @Column(nullable = false)
    private int requestedCount;

    @Column(nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant startedAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant endedAt;

    @OneToMany(mappedBy = "session", cascade = CascadeType.PERSIST)
    @OrderBy("position")
    private List<LearningSessionItem> items = new ArrayList<>();

    protected LearningSession() {
    }

    LearningSession(long memberId, String subjectCode, SessionMode mode, int requestedCount, Instant startedAt) {
        this.memberId = memberId;
        this.subjectCode = subjectCode;
        this.mode = mode;
        this.status = SessionStatus.ACTIVE;
        this.requestedCount = requestedCount;
        this.startedAt = startedAt;
    }

    void addQuestion(QuizQuestion question, QuestionSource source) {
        items.add(new LearningSessionItem(this, question, items.size() + 1, source));
    }

    Optional<LearningSessionItem> nextItem() {
        return items.stream().filter(item -> !item.isAnswered()).findFirst();
    }

    Optional<LearningSessionItem> itemAt(int position) {
        return position < 1 || position > items.size() ? Optional.empty() : Optional.of(items.get(position - 1));
    }

    void completeIfFinished(Instant now) {
        if (nextItem().isEmpty()) {
            status = SessionStatus.COMPLETED;
            endedAt = now;
        }
    }

    void end(Instant now) {
        if (status == SessionStatus.ACTIVE) {
            status = SessionStatus.ENDED;
            endedAt = now;
        }
    }

    Long getId() { return id; }
    SessionMode getMode() { return mode; }
    SessionStatus getStatus() { return status; }
    int getRequestedCount() { return requestedCount; }
    Instant getStartedAt() { return startedAt; }
    Instant getEndedAt() { return endedAt; }
    List<LearningSessionItem> getItems() { return List.copyOf(items); }
}
