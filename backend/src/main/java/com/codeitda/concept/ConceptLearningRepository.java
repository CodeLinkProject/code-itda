package com.codeitda.concept;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConceptLearningRepository extends JpaRepository<ConceptLearningRecord, Long> {
    Optional<ConceptLearningRecord> findByMemberIdAndConceptId(long memberId, long conceptId);
    List<ConceptLearningRecord> findByMemberId(long memberId);
}
