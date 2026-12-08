package com.codeitda.quiz;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface QuizQuestionRepository extends JpaRepository<QuizQuestion, Long> {
    @Query("select q.id from QuizQuestion q where q.subjectCode = :subjectCode order by q.id")
    List<Long> findIdsBySubject(String subjectCode);
}
