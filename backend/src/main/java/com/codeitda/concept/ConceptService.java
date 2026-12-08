package com.codeitda.concept;

import com.codeitda.global.ApiException;
import com.codeitda.member.MemberService;
import com.codeitda.subject.*;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @Transactional(readOnly = true)
public class ConceptService {
    public record SearchConcept(String code, String label, String description) {}
    public List<SearchConcept> searchableConcepts() {
        return subjects.list().stream().flatMap(subject -> concepts.findCurriculum(subject.subjectId()).stream())
            .map(c -> new SearchConcept(c.getCode(), c.getTitle(), c.getSummary())).toList();
    }
    public SearchConcept searchableConcept(String code) {
        var concept = concepts.findByCode(code).orElseThrow(() ->
            new ApiException(HttpStatus.NOT_FOUND, "CONCEPT_NOT_FOUND", "개념을 찾을 수 없습니다."));
        return new SearchConcept(concept.getCode(), concept.getTitle(), concept.getSummary());
    }

    public record Basic(Long conceptId, String conceptCode, String title, Long unitId) {}
    public record Tile(Long conceptId, String conceptCode, String title, String summary, boolean completed) {}
    public record UnitView(Long unitId, String unitCode, String name, List<Tile> concepts) {}
    public record AreaView(Long areaId, String areaCode, String name, List<UnitView> units) {}
    public record MapView(Long subjectId, String subjectCode, String name, int totalConcepts, long completedConcepts, List<AreaView> areas) {}
    public record Detail(Long conceptId, String conceptCode, String title, String summary, String content,
        String example, String dialectNote, Long subjectId, String subjectName, String areaName, String unitName,
        boolean completed, Instant completedAt) {}
    public record Completion(Long conceptId, boolean completed, Instant completedAt) {}

    private final ConceptRepository concepts;
    private final ConceptLearningRepository records;
    private final SubjectService subjects;
    private final MemberService members;
    public ConceptService(ConceptRepository concepts, ConceptLearningRepository records, SubjectService subjects, MemberService members) {
        this.concepts = concepts; this.records = records; this.subjects = subjects; this.members = members;
    }
    private Concept require(long id) {
        return concepts.findById(id).orElseThrow(() ->
            new ApiException(HttpStatus.NOT_FOUND, "CONCEPT_NOT_FOUND", "개념을 찾을 수 없습니다."));
    }
    public Basic getById(long id) { return basic(require(id)); }
    public Basic getByCode(String code) {
        return basic(concepts.findByCode(code).orElseThrow(() ->
            new ApiException(HttpStatus.NOT_FOUND, "CONCEPT_NOT_FOUND", "개념을 찾을 수 없습니다.")));
    }
    private Basic basic(Concept c) { return new Basic(c.getId(), c.getCode(), c.getTitle(), c.getUnit().getId()); }
    public Detail detail(long id, long memberId) {
        Concept c = require(id);
        var unit = c.getUnit();
        var area = unit.getArea();
        var subject = area.getSubject();
        var record = records.findByMemberIdAndConceptId(memberId, id).orElse(null);
        return new Detail(c.getId(), c.getCode(), c.getTitle(), c.getSummary(), c.getContent(), c.getExample(),
            c.getDialectNote(), subject.getId(), subject.getName(), area.getName(), unit.getName(),
            record != null, record == null ? null : record.getCompletedAt());
    }
    public MapView map(long subjectId, long memberId) {
        var subject = subjects.get(subjectId);
        var list = concepts.findCurriculum(subjectId);
        Set<Long> completed = new HashSet<>();
        records.findByMemberId(memberId).forEach(r -> completed.add(r.getConceptId()));
        var grouped = new LinkedHashMap<SubjectArea, LinkedHashMap<SubjectUnit, List<Tile>>>();
        for (Concept c : list) {
            var unit = c.getUnit();
            grouped.computeIfAbsent(unit.getArea(), key -> new LinkedHashMap<>())
                .computeIfAbsent(unit, key -> new ArrayList<>())
                .add(new Tile(c.getId(), c.getCode(), c.getTitle(), c.getSummary(), completed.contains(c.getId())));
        }
        var areas = grouped.entrySet().stream().map(a -> new AreaView(a.getKey().getId(), a.getKey().getCode(), a.getKey().getName(),
            a.getValue().entrySet().stream().map(u -> new UnitView(u.getKey().getId(), u.getKey().getCode(),
                u.getKey().getName(), List.copyOf(u.getValue()))).toList())).toList();
        return new MapView(subject.subjectId(), subject.subjectCode(), subject.name(), list.size(),
            list.stream().filter(c -> completed.contains(c.getId())).count(), areas);
    }
    @Transactional
    public Completion complete(long conceptId, long memberId) {
        require(conceptId);
        // Serialize completion for this member to preserve the first completion timestamp.
        members.lockForLearning(memberId);
        var record = records.findByMemberIdAndConceptId(memberId, conceptId)
            .orElseGet(() -> records.saveAndFlush(new ConceptLearningRecord(memberId, conceptId)));
        return new Completion(conceptId, true, record.getCompletedAt());
    }
}
