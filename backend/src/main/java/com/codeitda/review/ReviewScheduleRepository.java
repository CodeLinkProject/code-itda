package com.codeitda.review;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ReviewScheduleRepository extends JpaRepository<ReviewSchedule, Long> {
    Optional<ReviewSchedule> findByMemberIdAndQuestionId(long memberId, long questionId);

    @Query("""
        select r.question.id as questionId, r.dueAt as dueAt
        from ReviewSchedule r
        where r.memberId = :memberId and r.question.subjectCode = :subjectCode
        order by r.dueAt, r.question.id
        """)
    List<ScheduleEntry> findSchedule(long memberId, String subjectCode);

    interface ScheduleEntry {
        Long getQuestionId();
        Instant getDueAt();
    }
}
