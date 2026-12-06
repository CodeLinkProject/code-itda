package com.codeitda.concept;

import jakarta.persistence.*;
import java.time.Instant;

@Entity @Table(name = "concept_learning_records",
    uniqueConstraints = @UniqueConstraint(name = "uk_concept_completion", columnNames = {"member_id", "concept_id"}))
public class ConceptLearningRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "member_id", nullable = false) private Long memberId;
    @Column(name = "concept_id", nullable = false) private Long conceptId;
    @Column(name = "completed_at", nullable = false) private Instant completedAt;
    protected ConceptLearningRecord() {}
    ConceptLearningRecord(long memberId, long conceptId) {
        this.memberId = memberId; this.conceptId = conceptId; this.completedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }
    public Long getConceptId() { return conceptId; }
    public Instant getCompletedAt() { return completedAt; }
}
