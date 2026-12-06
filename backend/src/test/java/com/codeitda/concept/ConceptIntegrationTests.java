package com.codeitda.concept;

import com.jayway.jsonpath.JsonPath;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
 "spring.datasource.url=jdbc:h2:mem:concept;MODE=MySQL;DB_CLOSE_DELAY=-1",
 "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
 "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop",
 "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
@AutoConfigureMockMvc
@Sql(scripts = "file:../database/004_concept_seed.sql", config = @org.springframework.test.context.jdbc.SqlConfig(encoding = "UTF-8"))
class ConceptIntegrationTests {
 @Autowired MockMvc mvc;
 @Autowired JdbcTemplate jdbc;
 @Autowired ConceptService concepts;
 String signIn() throws Exception {
  String payload = "{\"email\":\"" + UUID.randomUUID() + "@example.com\",\"password\":\"StrongPassword123!\",\"nickname\":\"learner\"}";
  mvc.perform(post("/api/v1/auth/signup").header("X-CodeItda-Request", "web").contentType("application/json").content(payload)).andExpect(status().isCreated());
  String body = mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request", "web").contentType("application/json").content(payload)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  return JsonPath.read(body, "$.data.accessToken");
 }
 long subjectId() { return jdbc.queryForObject("select id from subjects where subject_code='DB'", Long.class); }
 long conceptId() { return concepts.getByCode("DB-01-01-01").conceptId(); }
 @Test void curriculumHasExactThirtyCodesAndContent() throws Exception {
  var expected = new ArrayList<String>();
  String[] units = {"DB-01-01","DB-01-02","DB-02-01","DB-02-02","DB-02-03"};
  int[] sizes = {5,5,8,8,4};
  for(int u=0;u<units.length;u++) for(int i=1;i<=sizes[u];i++) expected.add(units[u]+"-"+String.format("%02d",i));
  assertEquals(expected,jdbc.queryForList("select concept_code from concepts order by concept_code",String.class));
  assertEquals(2,jdbc.queryForObject("select count(*) from subject_areas",Integer.class));
  assertEquals(5,jdbc.queryForObject("select count(*) from subject_units",Integer.class));
  assertEquals(0,jdbc.queryForObject("select count(*) from concepts where length(content)<50 or length(example)=0 or length(dialect_note)=0",Integer.class));
  String token=signIn();
  mvc.perform(get("/api/v1/subjects/"+subjectId()+"/concept-map").header("Authorization","Bearer "+token))
   .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalConcepts").value(30))
   .andExpect(jsonPath("$.data.completedConcepts").value(0)).andExpect(jsonPath("$.data.areas.length()").value(2))
   .andExpect(jsonPath("$.data.areas[0].units[0].concepts[0].conceptCode").value("DB-01-01-01"));
  mvc.perform(get("/api/v1/concepts/"+conceptId()).header("Authorization","Bearer "+token))
   .andExpect(status().isOk()).andExpect(jsonPath("$.data.title").value("데이터 모델의 이해")).andExpect(jsonPath("$.data.completed").value(false));
 }
 @Test void completionIsIdempotentAndIsolated() throws Exception {
  String first=signIn(),second=signIn();
  String url="/api/v1/concepts/"+conceptId()+"/completion";
  String a=mvc.perform(put(url).header("Authorization","Bearer "+first)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  String b=mvc.perform(put(url).header("Authorization","Bearer "+first)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  assertEquals((String)JsonPath.read(a,"$.data.completedAt"),(String)JsonPath.read(b,"$.data.completedAt"));
  mvc.perform(get("/api/v1/subjects/"+subjectId()+"/concept-map").header("Authorization","Bearer "+first)).andExpect(jsonPath("$.data.completedConcepts").value(1));
  mvc.perform(get("/api/v1/subjects/"+subjectId()+"/concept-map").header("Authorization","Bearer "+second)).andExpect(jsonPath("$.data.completedConcepts").value(0));
 }
 @Test void unauthorizedAndMissingResourcesAreRejected() throws Exception {
  mvc.perform(get("/api/v1/subjects")).andExpect(status().isUnauthorized());
  mvc.perform(put("/api/v1/concepts/"+conceptId()+"/completion")).andExpect(status().isUnauthorized());
  String token=signIn();
  mvc.perform(get("/api/v1/concepts/not-a-number").header("Authorization","Bearer "+token)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
  mvc.perform(get("/api/v1/concepts/99999999").header("Authorization","Bearer "+token)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CONCEPT_NOT_FOUND"));
  mvc.perform(get("/api/v1/subjects/99999999/concept-map").header("Authorization","Bearer "+token)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SUBJECT_NOT_FOUND"));
 }
 @Test void seedCanBeRepeatedWithoutDuplicates() {
  var script=new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(new org.springframework.core.io.FileSystemResource("../database/004_concept_seed.sql"));
  script.setSqlScriptEncoding("UTF-8");
  script.execute(Objects.requireNonNull(jdbc.getDataSource()));
  assertEquals(30,jdbc.queryForObject("select count(*) from concepts",Integer.class));
  assertEquals(1,jdbc.queryForObject("select count(*) from subjects",Integer.class));
 }
 @Test void concurrentCompletionKeepsOneRecord() throws Exception {
  String token=signIn();
  String profile=mvc.perform(get("/api/v1/members/me").header("Authorization","Bearer "+token)).andReturn().getResponse().getContentAsString();
  long memberId=((Number)JsonPath.read(profile,"$.data.memberId")).longValue();
  var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
  try {
   var start=new java.util.concurrent.CountDownLatch(1);
   java.util.concurrent.Callable<String> action=()->{
    start.await();
    return mvc.perform(put("/api/v1/concepts/"+conceptId()+"/completion").header("Authorization","Bearer "+token))
      .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
   };
   var a=pool.submit(action); var b=pool.submit(action); start.countDown();
   String first=a.get(10,java.util.concurrent.TimeUnit.SECONDS),second=b.get(10,java.util.concurrent.TimeUnit.SECONDS);
   assertEquals((String)JsonPath.read(first,"$.data.completedAt"),(String)JsonPath.read(second,"$.data.completedAt"));
   assertEquals(1,jdbc.queryForObject("select count(*) from concept_learning_records where member_id=? and concept_id=?",Integer.class,memberId,conceptId()));
  } finally { pool.shutdownNow(); }
 }
 @Test void contentReviewUpdatesBaselineOnceWithoutChangingIdsCompletionsOrCustomEdits() throws Exception {
  long reviewedId=concepts.getByCode("DB-02-02-01").conceptId();
  long customId=concepts.getByCode("DB-02-01-04").conceptId();
  String customBefore=jdbc.queryForObject("select content from concepts where id=?",String.class,customId);
  String customText="사용자가 별도로 작성한 학습 설명으로 유지되어야 합니다. ".repeat(5);
  String token=signIn();
  String first=mvc.perform(put("/api/v1/concepts/"+reviewedId+"/completion").header("Authorization","Bearer "+token))
   .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  try {
   jdbc.update("update concepts set content=? where id=?", "서브쿼리는 SELECT 내부에 포함된 쿼리입니다. 값 하나를 반환하는 스칼라 서브쿼리, FROM의 파생 테이블, EXISTS·IN 조건 등으로 사용합니다. 스칼라 서브쿼리가 두 행 이상 반환하면 오류가 발생할 수 있습니다.\n상관 서브쿼리는 바깥 쿼리의 컬럼을 참조합니다. 문법상 행마다 평가되는 형태라도 실제 실행 계획은 옵티마이저가 변환할 수 있으므로 성능은 실행 계획으로 확인합니다.", reviewedId);
   jdbc.update("update concepts set content=? where id=?",customText,customId);
   var script=new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(new org.springframework.core.io.FileSystemResource("../database/005_concept_content_review.sql"));
   script.setSqlScriptEncoding("UTF-8");
   script.execute(Objects.requireNonNull(jdbc.getDataSource()));
   String revised=jdbc.queryForObject("select content from concepts where id=?",String.class,reviewedId);
   assertTrue(revised.contains("결과가 0행이면 NULL"));
   assertEquals(customText,jdbc.queryForObject("select content from concepts where id=?",String.class,customId));
   assertEquals(reviewedId,concepts.getByCode("DB-02-02-01").conceptId());
   script.execute(Objects.requireNonNull(jdbc.getDataSource()));
   assertEquals(revised,jdbc.queryForObject("select content from concepts where id=?",String.class,reviewedId));
   String after=mvc.perform(get("/api/v1/concepts/"+reviewedId).header("Authorization","Bearer "+token))
    .andExpect(status().isOk()).andExpect(jsonPath("$.data.completed").value(true)).andReturn().getResponse().getContentAsString();
   assertEquals((String)JsonPath.read(first,"$.data.completedAt"),(String)JsonPath.read(after,"$.data.completedAt"));
   assertEquals(30,jdbc.queryForObject("select count(*) from concepts",Integer.class));
  } finally { jdbc.update("update concepts set content=? where id=?",customBefore,customId); }
 }
}
