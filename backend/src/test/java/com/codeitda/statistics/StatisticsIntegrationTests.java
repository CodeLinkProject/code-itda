package com.codeitda.statistics;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:statistics;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
    "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop",
    "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
@AutoConfigureMockMvc
@Sql(scripts = "file:../database/004_concept_seed.sql", config = @org.springframework.test.context.jdbc.SqlConfig(encoding = "UTF-8"))
class StatisticsIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entityManager;
    @Autowired TransactionTemplate transactions;
    record User(long id, String token) {}
    User user() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        String payload = "{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\",\"nickname\":\"learner\"}";
        mvc.perform(post("/api/v1/auth/signup").header("X-CodeItda-Request", "web").contentType("application/json").content(payload)).andExpect(status().isCreated());
        String body = mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request", "web").contentType("application/json").content(payload))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new User(jdbc.queryForObject("select id from members where email = ?", Long.class, email), JsonPath.read(body, "$.data.accessToken"));
    }
    long subject() { return jdbc.queryForObject("select id from subjects where subject_code='DB'", Long.class); }
    String path() { return "/api/v1/statistics/subjects/" + subject(); }
    long concept(String code) { return jdbc.queryForObject("select id from concepts where concept_code=?", Long.class, code); }
    void record(User user, String code, String utc) throws Exception {
        long conceptId = concept(code);
        mvc.perform(put("/api/v1/concepts/" + conceptId + "/completion")
            .header("Authorization", "Bearer " + user.token())).andExpect(status().isOk());
        transactions.executeWithoutResult(status -> entityManager.createQuery("""
            update ConceptLearningRecord r set r.completedAt = :at
            where r.memberId = :member and r.conceptId = :concept
            """).setParameter("at", Instant.parse(utc + "Z"))
            .setParameter("member", user.id()).setParameter("concept", conceptId).executeUpdate());
    }

    @Test void emptyHistoryIncludesZeroDaysAndFullCurriculum() throws Exception {
        User user = user();
        mvc.perform(get(path()).header("Authorization", "Bearer " + user.token()).param("from", "2026-01-01").param("to", "2026-01-03"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.progress.totalConcepts").value(30))
            .andExpect(jsonPath("$.data.progress.completedConcepts").value(0))
            .andExpect(jsonPath("$.data.progress.remainingConcepts").value(30))
            .andExpect(jsonPath("$.data.progress.percentage").value(0))
            .andExpect(jsonPath("$.data.areas.length()").value(2))
            .andExpect(jsonPath("$.data.areas[0].units.length()").value(2))
            .andExpect(jsonPath("$.data.days.length()").value(3))
            .andExpect(jsonPath("$.data.days[1].completedConcepts").value(0))
            .andExpect(jsonPath("$.data.inactiveDays").value(3));
    }

    @Test void seoulBoundariesMemberSubjectIsolationAndLifetimeProgress() throws Exception {
        User user = user(), other = user();
        record(user, "DB-01-01-01", "2026-01-01T14:59:59.999999"); // Jan 1 Seoul
        record(user, "DB-01-01-02", "2026-01-01T15:00:00"); // Jan 2 inclusive start
        record(user, "DB-01-01-03", "2026-01-02T14:59:59.999999"); // Jan 2 inclusive end
        record(user, "DB-01-01-04", "2026-01-02T15:00:00"); // Jan 3 excluded
        record(other, "DB-01-01-05", "2026-01-01T16:00:00");
        // A second subject must not contribute to this subject's activity or progress.
        jdbc.update("insert into subjects(subject_code,name,display_order) values ('OTHER','Other',99)");
        long otherSubject = jdbc.queryForObject("select id from subjects where subject_code='OTHER'", Long.class);
        jdbc.update("insert into subject_areas(subject_id,area_code,name,display_order) values (?,'OTHER-A','Other',1)", otherSubject);
        long area = jdbc.queryForObject("select id from subject_areas where area_code='OTHER-A'", Long.class);
        jdbc.update("insert into subject_units(area_id,unit_code,name,display_order) values (?,'OTHER-U','Other',1)", area);
        long unit = jdbc.queryForObject("select id from subject_units where unit_code='OTHER-U'", Long.class);
        jdbc.update("insert into concepts(unit_id,concept_code,title,summary,content,example,dialect_note,display_order) values (?,'OTHER-C','Other','','','','',1)", unit);
        record(user, "OTHER-C", "2026-01-01T16:00:00");
        mvc.perform(get(path()).header("Authorization", "Bearer " + user.token()).param("from", "2026-01-02").param("to", "2026-01-02"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.progress.completedConcepts").value(4))
            .andExpect(jsonPath("$.data.progress.percentage").value(13))
            .andExpect(jsonPath("$.data.areas[0].units[0].progress.percentage").value(80))
            .andExpect(jsonPath("$.data.periodCompletedConcepts").value(2))
            .andExpect(jsonPath("$.data.days[0].date").value("2026-01-02"))
            .andExpect(jsonPath("$.data.days[0].completedConcepts").value(2))
            .andExpect(jsonPath("$.data.activeDays").value(1));
    }

    @Test void repeatedCompletionCountsOnceAndDefaultRangeIs365Days() throws Exception {
        User user = user();
        for (int i = 0; i < 2; i++) mvc.perform(put("/api/v1/concepts/" + concept("DB-02-01-01") + "/completion")
            .header("Authorization", "Bearer " + user.token())).andExpect(status().isOk());
        mvc.perform(get(path()).header("Authorization", "Bearer " + user.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.days.length()").value(365))
            .andExpect(jsonPath("$.data.progress.completedConcepts").value(1))
            .andExpect(jsonPath("$.data.periodCompletedConcepts").value(1));
    }

    @Test void authenticationValidationAndUnknownSubject() throws Exception {
        mvc.perform(get(path())).andExpect(status().isUnauthorized());
        User user = user();
        for (String[] dates : new String[][] {{"2026-01-02", "2026-01-01"}, {"2024-01-01", "2026-01-01"}, {"bad", "2026-01-01"}, {"9999-12-31", "9999-12-31"}}) {
            mvc.perform(get(path()).header("Authorization", "Bearer " + user.token()).param("from", dates[0]).param("to", dates[1]))
                .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/v1/statistics/subjects/9223372036854775807").header("Authorization", "Bearer " + user.token()))
            .andExpect(status().isNotFound());
        long empty = jdbc.queryForObject("select coalesce(max(id),0)+1 from subjects", Long.class);
        jdbc.update("insert into subjects(id,subject_code,name,display_order) values (?,'EMPTY','Empty',100)", empty);
        String body = mvc.perform(get("/api/v1/statistics/subjects/" + empty).header("Authorization", "Bearer " + user.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.progress.percentage").value(0))
            .andReturn().getResponse().getContentAsString();
        assertNotNull(body);
    }
}
