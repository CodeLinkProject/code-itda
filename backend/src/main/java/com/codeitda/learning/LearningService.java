package com.codeitda.learning;

import com.codeitda.learning.LearningDtos.Answer;
import com.codeitda.learning.LearningDtos.AnswerSummary;
import com.codeitda.learning.LearningDtos.Choice;
import com.codeitda.learning.LearningDtos.Overview;
import com.codeitda.learning.LearningDtos.Question;
import com.codeitda.learning.LearningDtos.Reviews;
import com.codeitda.learning.LearningDtos.Session;
import com.codeitda.quiz.QuizCatalog;
import com.codeitda.review.ReviewService;
import com.codeitda.review.ReviewService.ScheduledQuestion;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.codeitda.learning.LearningPolicy.SUBJECT_CODE;

@Service
@Transactional(readOnly = true)
public class LearningService {
    private final LearningSessionRepository sessions;
    private final LearningMemberLock memberLock;
    private final QuizCatalog catalog;
    private final ReviewService reviews;
    private final Clock clock;

    LearningService(
        LearningSessionRepository sessions, LearningMemberLock memberLock, QuizCatalog catalog,
        ReviewService reviews, Clock clock
    ) {
        this.sessions = sessions;
        this.memberLock = memberLock;
        this.catalog = catalog;
        this.reviews = reviews;
        this.clock = clock;
    }

    public Overview overview(long memberId) {
        var schedule = reviews.schedule(memberId, SUBJECT_CODE);
        var available = availableQuestions(schedule, now());
        String activeId = sessions.findIdByMemberIdAndStatus(memberId, SessionStatus.ACTIVE)
            .map(String::valueOf).orElse(null);
        return new Overview(SUBJECT_CODE, LearningPolicy.COUNTS, LearningPolicy.DEFAULT_COUNT,
            available.unseen().size(), available.due().size(), activeId);
    }

    public Reviews reviewOverview(long memberId) {
        Instant cutoff = now();
        var schedule = reviews.schedule(memberId, SUBJECT_CODE);
        var upcoming = schedule.stream().map(ScheduledQuestion::dueAt).filter(due -> due.isAfter(cutoff)).toList();
        return new Reviews(schedule.size() - upcoming.size(), upcoming.size(), upcoming.stream().findFirst().orElse(null));
    }

    @Transactional
    public Session start(long memberId, int count, SessionMode mode) {
        if (!LearningPolicy.COUNTS.contains(count)) {
            throw new LearningException(HttpStatus.BAD_REQUEST, "INVALID_COUNT", "문제 수는 5, 10, 15, 20개 중 고를 수 있어요.");
        }

        memberLock.acquire(memberId);
        var active = sessions.findByMemberIdAndStatus(memberId, SessionStatus.ACTIVE);
        if (active.isPresent()) {
            return sessionView(active.get());
        }

        Instant startedAt = now();
        var available = availableQuestions(reviews.schedule(memberId, SUBJECT_CODE), startedAt);
        var unseen = new ArrayList<>(available.unseen());
        Collections.shuffle(unseen);
        var selection = QuestionSelection.select(count, mode, unseen, available.due());
        if (selection.isEmpty()) {
            String message = mode == SessionMode.REVIEW_ONLY
                ? "지금 복습할 문제가 없어요."
                : "지금 풀 수 있는 신규·복습 문제가 없어요.";
            throw new LearningException(HttpStatus.CONFLICT, "NO_QUESTIONS", message);
        }

        var session = new LearningSession(memberId, SUBJECT_CODE, mode, count, startedAt);
        selection.forEach(item -> session.addQuestion(catalog.reference(item.questionId()), item.source()));
        return sessionView(sessions.save(session));
    }

    public Session get(long memberId, long sessionId) {
        return sessionView(ownedSession(memberId, sessionId));
    }

    @Transactional
    public Answer submit(long memberId, long sessionId, int position, int optionNumber) {
        memberLock.acquire(memberId);
        var session = ownedSession(memberId, sessionId);
        var item = session.itemAt(position).orElseThrow(LearningException::itemNotFound);

        if (item.isAnswered()) {
            if (item.getSelectedOptionNumber() == optionNumber) {
                return answerView(item);
            }
            throw new LearningException(HttpStatus.CONFLICT, "ALREADY_ANSWERED", "이미 제출한 답은 변경할 수 없어요.");
        }
        if (session.getStatus() != SessionStatus.ACTIVE) {
            throw new LearningException(HttpStatus.CONFLICT, "SESSION_CLOSED", "종료한 세션에는 답을 제출할 수 없어요.");
        }
        if (session.nextItem().filter(next -> next == item).isEmpty()) {
            throw new LearningException(HttpStatus.CONFLICT, "OUT_OF_ORDER", "현재 문항부터 풀어 주세요.");
        }
        var question = item.getQuestion();
        if (question.getOptions().stream().noneMatch(option -> option.getOptionNumber() == optionNumber)) {
            throw new LearningException(HttpStatus.BAD_REQUEST, "INVALID_OPTION", "이 문항에 있는 선택지를 골라 주세요.");
        }

        Instant answeredAt = now();
        boolean correct = question.getCorrectOptionNumber() == optionNumber;
        Instant nextReviewAt = reviews.recordAnswer(memberId, question, correct, answeredAt);
        item.answer(optionNumber, correct, answeredAt, nextReviewAt);
        session.completeIfFinished(answeredAt);
        return answerView(item);
    }

    public Answer explanation(long memberId, long sessionId, int position) {
        return ownedSession(memberId, sessionId).itemAt(position)
            .filter(LearningSessionItem::isAnswered)
            .map(LearningService::answerView)
            .orElseThrow(LearningException::itemNotFound);
    }

    @Transactional
    public Session end(long memberId, long sessionId) {
        memberLock.acquire(memberId);
        var session = ownedSession(memberId, sessionId);
        session.end(now());
        return sessionView(session);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private LearningSession ownedSession(long memberId, long sessionId) {
        return sessions.findByIdAndMemberId(sessionId, memberId).orElseThrow(LearningException::sessionNotFound);
    }

    private Availability availableQuestions(List<ScheduledQuestion> schedule, Instant cutoff) {
        Set<Long> seen = schedule.stream().map(ScheduledQuestion::questionId).collect(Collectors.toSet());
        List<Long> unseen = catalog.questionIds(SUBJECT_CODE).stream().filter(id -> !seen.contains(id)).toList();
        List<Long> due = schedule.stream().filter(item -> !item.dueAt().isAfter(cutoff))
            .map(ScheduledQuestion::questionId).toList();
        return new Availability(unseen, due);
    }

    private static Session sessionView(LearningSession session) {
        var items = session.getItems();
        var answers = items.stream().filter(LearningSessionItem::isAnswered)
            .map(item -> new AnswerSummary(item.getPosition(), item.getSource(), item.isCorrect())).toList();
        int correctCount = (int) answers.stream().filter(AnswerSummary::correct).count();
        Question current = session.getStatus() == SessionStatus.ACTIVE
            ? session.nextItem().map(LearningService::questionView).orElseThrow()
            : null;
        return new Session(session.getId().toString(), session.getStatus(), session.getMode(),
            session.getRequestedCount(), items.size(), answers.size(), correctCount, session.getStartedAt(),
            session.getEndedAt(), current, answers);
    }

    private static Question questionView(LearningSessionItem item) {
        var question = item.getQuestion();
        var options = question.getOptions().stream()
            .map(option -> new Choice(option.getOptionNumber(), option.getOptionText())).toList();
        return new Question(item.getPosition(), question.getId().toString(), question.getPrompt(), item.getSource(), options);
    }

    private static Answer answerView(LearningSessionItem item) {
        var question = item.getQuestion();
        return new Answer(questionView(item), item.getSelectedOptionNumber(), question.getCorrectOptionNumber(),
            item.isCorrect(), question.getExplanation(), question.getConceptCode(), item.getAnsweredAt(), item.getNextReviewAt());
    }

    private record Availability(List<Long> unseen, List<Long> due) {
    }
}
