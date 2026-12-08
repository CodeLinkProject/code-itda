package com.codeitda.learning;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public final class LearningDtos {
    private LearningDtos() {
    }

    public record Data<T>(T data) {
    }

    public record Failure(String code, String message) {
    }

    public record StartRequest(
        @JsonDeserialize(using = JsonInteger.class) @NotNull Integer count, @NotNull SessionMode mode
    ) {
    }

    public record AnswerRequest(@JsonDeserialize(using = JsonInteger.class) @NotNull @Min(1) @Max(4) Integer optionNumber) {
    }

    static final class JsonInteger extends ValueDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Integer.class, "Expected a JSON integer");
            }
            return parser.getIntValue();
        }
    }

    public record Overview(
        String subjectCode, List<Integer> allowedCounts, int defaultCount, int newCount, int dueCount,
        String activeSessionId
    ) {
    }

    public record Reviews(int dueCount, int upcomingCount, Instant nextDueAt) {
    }

    public record Choice(int number, String text) {
    }

    public record Question(int position, String questionId, String prompt, QuestionSource source, List<Choice> options) {
    }

    public record Answer(
        Question question, int selectedOptionNumber, int correctOptionNumber, boolean correct,
        String explanation, String conceptCode, Instant answeredAt, Instant nextReviewAt
    ) {
    }

    public record AnswerSummary(int position, QuestionSource source, boolean correct) {
    }

    public record Session(
        String id, SessionStatus status, SessionMode mode, int requestedCount, int totalCount, int answeredCount,
        int correctCount, Instant startedAt, Instant endedAt, Question currentQuestion, List<AnswerSummary> answers
    ) {
    }
}
