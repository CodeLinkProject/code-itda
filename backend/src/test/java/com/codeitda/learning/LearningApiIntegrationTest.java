package com.codeitda.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("learning-test")
class LearningApiIntegrationTest {
    private static final String ROOT = LearningController.BASE_PATH;
    private static final Instant NOW = Instant.parse("2026-12-01T03:30:00.123456Z");

    @Autowired MockMvc mvc;
    @Autowired DataSource dataSource;
    @Autowired JdbcClient jdbc;
    @Autowired ObjectMapper mapper;
    @Autowired LearningHistoryService history;
    @MockitoBean Clock clock;

    @BeforeEach
    void fixClock() {
        given(clock.instant()).willReturn(NOW);
    }

    @Test
    void validatesRealSeedAndRerunPreservesQuestionAndOptionIds() {
        var questionIds = jdbc.sql("SELECT id FROM quiz_question ORDER BY id").query(Long.class).list();
        var optionIds = jdbc.sql("SELECT id FROM quiz_option ORDER BY id").query(Long.class).list();
        assertThat(questionIds).hasSize(90);
        assertThat(optionIds).hasSize(360);
        new ResourceDatabasePopulator(new ClassPathResource("learning/002-db-questions.sql")).execute(dataSource);

        assertThat(jdbc.sql("SELECT id FROM quiz_question ORDER BY id").query(Long.class).list()).isEqualTo(questionIds);
        assertThat(jdbc.sql("SELECT id FROM quiz_option ORDER BY id").query(Long.class).list()).isEqualTo(optionIds);
        assertThat(jdbc.sql("""
            SELECT COUNT(*) FROM quiz_question WHERE subject_code = 'DB' GROUP BY concept_code
            """).query(Integer.class).list()).hasSize(30).containsOnly(3);
        assertThat(jdbc.sql("""
            SELECT COUNT(*) FROM quiz_option GROUP BY question_id
            """).query(Integer.class).list()).hasSize(90).containsOnly(4);
        assertThat(jdbc.sql("""
            SELECT COUNT(*) FROM quiz_question q JOIN quiz_option o
            ON o.question_id = q.id AND o.option_number = q.correct_option_number
            """).query(Integer.class).single()).isEqualTo(90);
    }

    @Test
    void requiresAuthenticationAndMemberIdentity() throws Exception {
        mvc.perform(get(ROOT + "/overview").accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get(ROOT + "/overview").with(user("default-user")))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("MEMBER_REQUIRED"));
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk());
    }

    @Test
    void rejectsInvalidInputsAndDoesNotExposeAnswersBeforeSubmission() throws Exception {
        start(1010, 6, "MIXED").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_COUNT"));
        start(1010, 5, "UNKNOWN").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        start(1010, 5, "REVIEW_ONLY").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NO_QUESTIONS"));

        JsonNode started = data(start(1010, 5, "MIXED")
            .andExpect(jsonPath("$.data.currentQuestion.correctOptionNumber").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.data.currentQuestion.explanation").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.data.currentQuestion.conceptCode").doesNotHaveJsonPath()));
        String id = started.get("id").asString();
        assertThat(data(start(1010, 20, "REVIEW_ONLY")).get("id").asString()).isEqualTo(id);
        mvc.perform(get(path(id) + "/items/1/explanation").with(member(1010)))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ITEM_NOT_FOUND"));
        answer(1010, id, 2, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OUT_OF_ORDER"));
        answer(1010, id, 1, 5).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void rejectsNonIntegerJsonWithoutStartingOrRecordingAnAttempt() throws Exception {
        long memberId = 1011;
        for (String invalidCount : List.of("5.9", "\"5\"")) {
            mvc.perform(post(ROOT + "/sessions").with(member(memberId))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"count\":" + invalidCount + ",\"mode\":\"MIXED\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        mvc.perform(get(ROOT + "/overview").with(member(memberId)))
            .andExpect(jsonPath("$.data.activeSessionId").value(nullValue()));

        String id = data(start(memberId, 5, "MIXED")).get("id").asString();
        for (String invalidOption : List.of("1.9", "\"1\"")) {
            mvc.perform(post(path(id) + "/items/1/answer").with(member(memberId))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"optionNumber\":" + invalidOption + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        mvc.perform(get(path(id)).with(member(memberId)))
            .andExpect(jsonPath("$.data.answeredCount").value(0));
        assertThat(jdbc.sql("SELECT COUNT(*) FROM review_schedule WHERE member_id = :id")
            .param("id", memberId).query(Integer.class).single()).isZero();
    }

    @Test
    void gradesPersistsAndSchedulesReviewsOnlyWhenDue() throws Exception {
        long memberId = 1020;
        JsonNode started = data(start(memberId, 5, "MIXED"));
        String id = started.get("id").asString();
        String questionId = questionId(started);
        int correct = correctOption(questionId);
        int wrong = differentOption(correct);

        JsonNode first = data(answer(memberId, id, 1, wrong)
            .andExpect(jsonPath("$.data.correct").value(false))
            .andExpect(jsonPath("$.data.correctOptionNumber").value(correct))
            .andExpect(jsonPath("$.data.nextReviewAt").value(NOW.plus(1, ChronoUnit.DAYS).toString())));
        assertThat(first.get("conceptCode").asString()).startsWith("DB-");
        assertThat(data(answer(memberId, id, 1, wrong))).isEqualTo(first);
        answer(memberId, id, 1, correct).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_ANSWERED"));
        assertThat(data(mvc.perform(get(path(id) + "/items/1/explanation").with(member(memberId))))).isEqualTo(first);

        end(memberId, id).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ENDED"))
            .andExpect(jsonPath("$.data.answeredCount").value(1)).andExpect(jsonPath("$.data.currentQuestion").value(nullValue()));
        answer(memberId, id, 2, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SESSION_CLOSED"));
        assertThat(data(answer(memberId, id, 1, wrong))).isEqualTo(first);
        assertThat(data(end(memberId, id)).get("endedAt").asString()).isEqualTo(NOW.toString());
        overview(memberId).andExpect(jsonPath("$.data.newCount").value(89)).andExpect(jsonPath("$.data.dueCount").value(0));
        mvc.perform(get(ROOT + "/reviews").with(member(memberId))).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.upcomingCount").value(1));

        var attempts = history.attempts(memberId, NOW, NOW.plusSeconds(1), PageRequest.of(0, 10));
        assertThat(attempts.getContent()).singleElement().satisfies(attempt -> {
            assertThat(attempt.questionId()).isEqualTo(Long.parseLong(questionId));
            assertThat(attempt.source()).isEqualTo(QuestionSource.NEW);
            assertThat(attempt.correct()).isFalse();
            assertThat(attempt.nextReviewAt()).isEqualTo(NOW.plus(1, ChronoUnit.DAYS));
        });
        assertThat(history.attempts(memberId, NOW.minusSeconds(1), NOW, PageRequest.of(0, 10))).isEmpty();

        Instant dueAt = NOW.plus(1, ChronoUnit.DAYS);
        given(clock.instant()).willReturn(dueAt.minus(1, ChronoUnit.MICROS));
        overview(memberId).andExpect(jsonPath("$.data.dueCount").value(0));
        given(clock.instant()).willReturn(dueAt);
        overview(memberId).andExpect(jsonPath("$.data.dueCount").value(1));
        JsonNode review = data(start(memberId, 5, "REVIEW_ONLY")
            .andExpect(jsonPath("$.data.totalCount").value(1))
            .andExpect(jsonPath("$.data.currentQuestion.source").value("REVIEW")));
        assertThat(questionId(review)).isEqualTo(questionId);
        String reviewId = review.get("id").asString();
        answer(memberId, reviewId, 1, correct).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.correct").value(true))
            .andExpect(jsonPath("$.data.nextReviewAt").value(dueAt.plus(3, ChronoUnit.DAYS).toString()));
        mvc.perform(get(path(reviewId)).with(member(memberId))).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    void cannotReadOrMutateAnotherMembersSession() throws Exception {
        JsonNode session = data(start(1030, 5, "MIXED"));
        String id = session.get("id").asString();
        data(answer(1030, id, 1, 1));

        mvc.perform(get(path(id)).with(member(1031))).andExpect(status().isNotFound());
        mvc.perform(get(path(id) + "/items/1/explanation").with(member(1031))).andExpect(status().isNotFound());
        answer(1031, id, 2, 1).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SESSION_NOT_FOUND"));
        end(1031, id).andExpect(status().isNotFound());
        assertThat(history.attempts(1031, NOW.minusSeconds(1), NOW.plusSeconds(1), PageRequest.of(0, 10))).isEmpty();
        overview(1031).andExpect(jsonPath("$.data.newCount").value(90)).andExpect(jsonPath("$.data.activeSessionId").value(nullValue()));
        mvc.perform(get(path(id)).with(member(1030))).andExpect(jsonPath("$.data.status").value("ACTIVE"))
            .andExpect(jsonPath("$.data.answeredCount").value(1));
    }

    @Test
    void completesFullSessionWithDistinctQuestionsAndKeepsCompletedResult() throws Exception {
        long memberId = 1040;
        JsonNode current = data(start(memberId, 5, "MIXED"));
        String id = current.get("id").asString();
        Set<String> seen = new HashSet<>();
        for (int position = 1; position <= 5; position++) {
            String questionId = questionId(current);
            assertThat(seen.add(questionId)).isTrue();
            data(answer(memberId, id, position, correctOption(questionId)));
            current = data(mvc.perform(get(path(id)).with(member(memberId))));
        }
        assertThat(current.get("status").asString()).isEqualTo("COMPLETED");
        assertThat(current.get("answeredCount").asInt()).isEqualTo(5);
        assertThat(current.get("correctCount").asInt()).isEqualTo(5);
        assertThat(current.get("currentQuestion").isNull()).isTrue();
        assertThat(data(end(memberId, id))).isEqualTo(current);
        overview(memberId).andExpect(jsonPath("$.data.newCount").value(85)).andExpect(jsonPath("$.data.activeSessionId").value(nullValue()));
    }

    @Test
    void endingBeforeFirstAnswerLeavesQuestionsUnseen() throws Exception {
        long memberId = 1050;
        String id = data(start(memberId, 5, "MIXED")).get("id").asString();
        assertThat(data(end(memberId, id)).get("answeredCount").asInt()).isZero();
        overview(memberId).andExpect(jsonPath("$.data.newCount").value(90)).andExpect(jsonPath("$.data.dueCount").value(0));
    }

    @Test
    void mixesDueReviewAndNewQuestionsWhileSkippingFutureReviews() throws Exception {
        long memberId = 1055;
        JsonNode session = data(start(memberId, 5, "MIXED"));
        String firstId = session.get("id").asString();
        String dueQuestionId = questionId(session);
        data(answer(memberId, firstId, 1, differentOption(correctOption(dueQuestionId))));
        session = data(mvc.perform(get(path(firstId)).with(member(memberId))));
        String futureQuestionId = questionId(session);
        data(answer(memberId, firstId, 2, correctOption(futureQuestionId)));
        data(end(memberId, firstId));

        given(clock.instant()).willReturn(NOW.plus(1, ChronoUnit.DAYS));
        JsonNode current = data(start(memberId, 5, "MIXED"));
        String mixedId = current.get("id").asString();
        Set<String> seen = new HashSet<>();
        for (int position = 1; position <= 5; position++) {
            String questionId = questionId(current);
            String source = current.get("currentQuestion").get("source").asString();
            assertThat(seen.add(questionId)).isTrue();
            assertThat(questionId).isNotEqualTo(futureQuestionId);
            assertThat(source).isEqualTo(questionId.equals(dueQuestionId) ? "REVIEW" : "NEW");
            data(answer(memberId, mixedId, position, 1));
            current = data(mvc.perform(get(path(mixedId)).with(member(memberId))));
        }
        assertThat(seen).contains(dueQuestionId);
    }

    @Test
    void simultaneousStartsAndAnswersUseOneSessionAndOneAttempt() throws Exception {
        long memberId = 1060;
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            CountDownLatch startGate = new CountDownLatch(1);
            var first = executor.submit(() -> {
                assertThat(startGate.await(5, TimeUnit.SECONDS)).isTrue();
                return data(start(memberId, 5, "MIXED"));
            });
            var second = executor.submit(() -> {
                assertThat(startGate.await(5, TimeUnit.SECONDS)).isTrue();
                return data(start(memberId, 10, "MIXED"));
            });
            startGate.countDown();
            String id = first.get(10, TimeUnit.SECONDS).get("id").asString();
            assertThat(second.get(10, TimeUnit.SECONDS).get("id").asString()).isEqualTo(id);

            CountDownLatch answerGate = new CountDownLatch(1);
            var answerOne = executor.submit(() -> {
                assertThat(answerGate.await(5, TimeUnit.SECONDS)).isTrue();
                return answer(memberId, id, 1, 1).andReturn().getResponse().getStatus();
            });
            var answerTwo = executor.submit(() -> {
                assertThat(answerGate.await(5, TimeUnit.SECONDS)).isTrue();
                return answer(memberId, id, 1, 2).andReturn().getResponse().getStatus();
            });
            answerGate.countDown();
            assertThat(List.of(answerOne.get(10, TimeUnit.SECONDS), answerTwo.get(10, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(200, 409);
        }
        assertThat(history.attempts(memberId, NOW, NOW.plusSeconds(1), PageRequest.of(0, 10)).getContent()).hasSize(1);
    }

    @Test
    void concurrentEndAndAnswerLeaveMatchingAttemptAndReview() throws Exception {
        long memberId = 1061;
        String id = data(start(memberId, 5, "MIXED")).get("id").asString();
        int answerStatus;
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var gate = new CountDownLatch(1);
            var submit = executor.submit(() -> {
                assertThat(gate.await(5, TimeUnit.SECONDS)).isTrue();
                return answer(memberId, id, 1, 1).andReturn().getResponse().getStatus();
            });
            var close = executor.submit(() -> {
                assertThat(gate.await(5, TimeUnit.SECONDS)).isTrue();
                return data(end(memberId, id));
            });
            gate.countDown();
            answerStatus = submit.get(10, TimeUnit.SECONDS);
            assertThat(close.get(10, TimeUnit.SECONDS).get("status").asString()).isEqualTo("ENDED");
        }
        assertThat(answerStatus).isIn(200, 409);
        int accepted = answerStatus == 200 ? 1 : 0;
        mvc.perform(get(path(id)).with(member(memberId)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.answeredCount").value(accepted))
            .andExpect(jsonPath("$.data.currentQuestion").value(nullValue()));
        assertThat(history.attempts(memberId, NOW, NOW.plusSeconds(1), PageRequest.of(0, 10)).getContent())
            .hasSize(accepted);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM review_schedule WHERE member_id = :id")
            .param("id", memberId).query(Integer.class).single()).isEqualTo(accepted);
        answer(memberId, id, 2, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SESSION_CLOSED"));
    }

    private ResultActions overview(long memberId) throws Exception {
        return mvc.perform(get(ROOT + "/overview").with(member(memberId))).andExpect(status().isOk());
    }

    private ResultActions start(long memberId, int count, String mode) throws Exception {
        return mvc.perform(post(ROOT + "/sessions").with(member(memberId))
            .contentType(MediaType.APPLICATION_JSON).content(startBody(count, mode)));
    }

    private ResultActions answer(long memberId, String id, int position, int optionNumber) throws Exception {
        return mvc.perform(post(path(id) + "/items/" + position + "/answer").with(member(memberId))
            .contentType(MediaType.APPLICATION_JSON).content("{\"optionNumber\":" + optionNumber + "}"));
    }

    private ResultActions end(long memberId, String id) throws Exception {
        return mvc.perform(post(path(id) + "/end").with(member(memberId)));
    }

    private JsonNode data(ResultActions result) throws Exception {
        var response = result.andExpect(status().isOk()).andReturn().getResponse();
        return mapper.readTree(response.getContentAsString()).get("data");
    }

    private int correctOption(String questionId) {
        return jdbc.sql("SELECT correct_option_number FROM quiz_question WHERE id = :id")
            .param("id", Long.parseLong(questionId)).query(Integer.class).single();
    }

    private static int differentOption(int option) {
        return option == 1 ? 2 : 1;
    }

    private static String questionId(JsonNode session) {
        return session.get("currentQuestion").get("questionId").asString();
    }

    private static String path(String id) {
        return ROOT + "/sessions/" + id;
    }

    private static String startBody(int count, String mode) {
        return "{\"count\":" + count + ",\"mode\":\"" + mode + "\"}";
    }

    private static RequestPostProcessor member(long memberId) {
        return jwt().jwt(token -> token.subject(Long.toString(memberId)));
    }
}
