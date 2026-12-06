package com.codeitda.statistics;

import com.codeitda.concept.ConceptService;
import com.codeitda.global.ApiException;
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
    public record View(long subjectId, String subjectName, String timeZone, LocalDate from, LocalDate to,
                       Progress progress, List<Area> areas, int periodCompletedConcepts,
                       long activeDays, long inactiveDays, List<Day> days) {}
    private final ConceptService concepts;
    private final EntityManager entityManager;

    public StatisticsService(ConceptService concepts, EntityManager entityManager) {
        this.concepts = concepts;
        this.entityManager = entityManager;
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
            .setParameter("start", from.atStartOfDay(ZONE).toInstant())
            .setParameter("end", to.plusDays(1).atStartOfDay(ZONE).toInstant())
            .getResultList();
        Map<LocalDate, Integer> counts = new HashMap<>();
        timestamps.forEach(t -> counts.merge(t.atZone(ZONE).toLocalDate(), 1, Integer::sum));
        var days = from.datesUntil(to.plusDays(1)).map(d -> new Day(d, counts.getOrDefault(d, 0))).toList();
        long activeDays = days.stream().filter(d -> d.completedConcepts() > 0).count();
        return new View(subjectId, map.name(), ZONE.getId(), from, to,
            progress(map.totalConcepts(), map.completedConcepts()), areas, timestamps.size(),
            activeDays, days.size() - activeDays, days);
    }
}
