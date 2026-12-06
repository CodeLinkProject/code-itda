package com.codeitda.concept;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ConceptRepository extends JpaRepository<Concept, Long> {
    @EntityGraph(attributePaths = {"unit", "unit.area", "unit.area.subject"})
    @Query("select c from Concept c where c.unit.area.subject.id = :id order by c.unit.area.displayOrder, c.unit.displayOrder, c.displayOrder, c.id")
    List<Concept> findCurriculum(@Param("id") long subjectId);
    Optional<Concept> findByCode(String code);
}
