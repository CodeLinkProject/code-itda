package com.codeitda.statistics;

import com.codeitda.concept.ConceptService;
import com.codeitda.global.ApiException;
import com.codeitda.learning.LearningHistoryService;
import com.codeitda.learning.LearningService;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class StatisticsService {
    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    public record Progress(long totalConcepts, long completedConcepts, long remainingConcepts, int percentage) {}
    public record Unit(long unitId, String name, Progress progress) {}
    public record Area(long areaId, String name, Progress progress, List<Unit> units) {}
    public record Day(LocalDate date, int completedConcepts) {}
    public record Mistakes(String conceptCode, String title, long count) {}
    public record ConceptAttempts(String conceptCode, String title, long answered, long incorrect) {}
    public record UnitAttempts(String unitCode, String name, long answered, long incorrect) {}
    public record Quiz(long answered, long correct, Integer accuracy, int dueReviews, List<Mistakes> mistakes,
                       List<ConceptAttempts> conceptAttempts, List<UnitAttempts> unitAttempts) {}
    public record View(long subjectId, String subjectName, String timeZone, LocalDate from, LocalDate to,
                       Progress progress, List<Area> areas, int periodCompletedConcepts,
                       long activeDays, long inactiveDays, List<Day> days, Quiz quiz) {}
    private final ConceptService concepts;
    private final EntityManager entityManager;
    private final LearningHistoryService history;
    private final LearningService learning;

    public StatisticsService(ConceptService concepts, EntityManager entityManager, LearningHistoryService history, LearningService learning) {
        this.concepts = concepts;
        this.entityManager = entityManager;
        this.history = history;
        this.learning = learning;
    }

    private Progress progress(long total, long completed) {
        return new Progress(total, completed, total - completed,
            total == 0 ? 0 : (int) Math.round(completed * 100.0 / total));
    }

    public View get(long subjectId, long memberId, LocalDate requestedFrom, LocalDate requestedTo) {
        LocalDate today = LocalDate.now(ZONE);
        LocalDate to = requestedTo == null ? today : requestedTo;
        LocalDate from = requestedFrom == null ? to.minusDays(364) : requestedFrom;
        if (from.isAfter(to) || to.isAfter(today) || from.isBefore(to.minusDays(365))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATISTICS_RANGE",
                "오늘까지의 날짜를 최대 366일 범위로 선택해주세요.");
        }
        var map = concepts.map(subjectId, memberId);
        Instant start = from.atStartOfDay(ZONE).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(ZONE).toInstant();
        var areas = map.areas().stream().map(a -> {
            var units = a.units().stream().map(u -> new Unit(u.unitId(), u.name(),
                progress(u.concepts().size(), u.concepts().stream().filter(ConceptService.Tile::completed).count()))).toList();
            return new Area(a.areaId(), a.name(), progress(
                units.stream().mapToLong(u -> u.progress().totalConcepts()).sum(),
                units.stream().mapToLong(u -> u.progress().completedConcepts()).sum()), units);
        }).toList();

        // Dedicated statistics query: restrict by member, subject and a half-open UTC interval.
        // Convert instants in Java so MySQL timezone tables are not required.
        var timestamps = entityManager.createQuery("""
            select r.completedAt from ConceptLearningRecord r, Concept c
            where r.conceptId = c.id and r.memberId = :memberId
              and c.unit.area.subject.id = :subjectId
              and r.completedAt >= :start and r.completedAt < :end
            """, Instant.class)
            .setParameter("memberId", memberId).setParameter("subjectId", subjectId)
            .setParameter("start", start)
            .setParameter("end", end)
            .getResultList();
        Map<LocalDate, Integer> counts = new HashMap<>();
        timestamps.forEach(t -> counts.merge(t.atZone(ZONE).toLocalDate(), 1, Integer::sum));
        var days = from.datesUntil(to.plusDays(1)).map(d -> new Day(d, counts.getOrDefault(d, 0))).toList();
        long activeDays = days.stream().filter(d -> d.completedConcepts() > 0).count();
        return new View(subjectId, map.name(), ZONE.getId(), from, to,
            progress(map.totalConcepts(), map.completedConcepts()), areas, timestamps.size(),
            activeDays, days.size() - activeDays, days, quiz(map, memberId, start, end));
    }

    private Quiz quiz(ConceptService.MapView map, long memberId, Instant start, Instant end) {
        if (!"DB".equals(map.subjectCode())) return null;
        var counts = history.counts(memberId, map.subjectCode(), start, end);
        long answered = counts.stream().mapToLong(LearningHistoryService.ConceptCount::total).sum();
        long correct = counts.stream().filter(LearningHistoryService.ConceptCount::correct)
            .mapToLong(LearningHistoryService.ConceptCount::total).sum();
        var titles = new HashMap<String, String>();
        map.areas().forEach(area -> area.units().forEach(unit ->
            unit.concepts().forEach(concept -> titles.put(concept.conceptCode(), concept.title()))));
        var mistakes = counts.stream().filter(count -> !count.correct())
            .map(count -> new Mistakes(count.conceptCode(), titles.getOrDefault(count.conceptCode(), count.conceptCode()), count.total()))
            .sorted(Comparator.comparingLong(Mistakes::count).reversed().thenComparing(Mistakes::conceptCode)).limit(5).toList();
        Integer accuracy = answered == 0 ? null : (int) Math.round(correct * 100.0 / answered);
        Map<String, long[]> totals = new HashMap<>();
        counts.forEach(count -> {
            long[] values = totals.computeIfAbsent(count.conceptCode(), ignored -> new long[2]);
            values[0] += count.total();
            if (!count.correct()) values[1] += count.total();
        });
        var conceptAttempts = map.areas().stream().flatMap(area -> area.units().stream())
            .flatMap(unit -> unit.concepts().stream())
            .filter(concept -> totals.containsKey(concept.conceptCode()))
            .map(concept -> {
                var values = totals.get(concept.conceptCode());
                return new ConceptAttempts(concept.conceptCode(), concept.title(), values[0], values[1]);
            }).toList();
        var unitAttempts = map.areas().stream().flatMap(area -> area.units().stream())
            .map(unit -> {
                long total = 0, wrong = 0;
                for (var concept : unit.concepts()) {
                    var values = totals.get(concept.conceptCode());
                    if (values != null) { total += values[0]; wrong += values[1]; }
                }
                return new UnitAttempts(unit.unitCode(), unit.name(), total, wrong);
            }).toList();
        return new Quiz(answered, correct, accuracy, learning.reviewOverview(memberId).dueCount(), mistakes,
            conceptAttempts, unitAttempts);
    }
}
