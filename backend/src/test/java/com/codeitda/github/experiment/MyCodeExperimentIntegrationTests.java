package com.codeitda.github.experiment;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:mycode;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa",
    "spring.datasource.password=","spring.jpa.hibernate.ddl-auto=create-drop",
    "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
    "auth.session-cleanup.enabled=false"
})
@AutoConfigureMockMvc
@Sql(scripts="file:../database/004_concept_seed.sql",config=@org.springframework.test.context.jdbc.SqlConfig(encoding="UTF-8"))
class MyCodeExperimentIntegrationTests {
    @Autowired MockMvc mvc;
    @MockitoBean PublicCodeCollector collector;
    private static final String PATH="/api/v1/experiments/github-a/analyze";
    private static final String ONE="{\"owner\":\"owner\",\"name\":\"repo\"}";
    private String token;
    @BeforeEach void login() throws Exception {
        String payload="{\"email\":\""+UUID.randomUUID()+"@example.com\",\"password\":\"StrongPassword123!\",\"nickname\":\"test\"}";
        mvc.perform(post("/api/v1/auth/signup").header("X-CodeItda-Request","web").contentType("application/json").content(payload)).andExpect(status().isCreated());
        String body=mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request","web").contentType("application/json").content(payload))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        token=JsonPath.read(body,"$.data.accessToken");
    }
    private String body(String repositories) { return "{\"conceptCode\":\"DB-01-01-02\",\"repositories\":"+repositories+"}"; }
    private PublicCodeCollector.Loaded loaded(boolean partial) {
        return new PublicCodeCollector.Loaded(new PublicCodeCollector.Snapshot("owner/repo","a".repeat(40),Instant.now(),1,
            List.of(new PublicCodeCollector.SourceFile("src/Student.java","package demo;\n@Entity\nclass Student {}")),partial,partial?"부분 분석":""),false);
    }
    @Test void requiresAuthenticationAndRejectsInvalidOrDuplicateInputs() throws Exception {
        mvc.perform(post(PATH).contentType("application/json").content(body("["+ONE+"]"))).andExpect(status().isUnauthorized());
        for(String repos:new String[]{"[]","[null]","["+ONE+","+ONE+"]","[{\"owner\":\"https://evil.example\",\"name\":\"repo\"}]","["+ONE+","+ONE+","+ONE+"]"}) {
            mvc.perform(post(PATH).header("Authorization","Bearer "+token).contentType("application/json").content(body(repos)))
                .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(collector);
    }
    @Test void returnsEvidencePinnedUrlAndPerRepositoryErrors() throws Exception {
        when(collector.load(eq(new PublicCodeCollector.Repository("owner","repo")),eq(false),anyLong()))
            .thenReturn(loaded(false));
        when(collector.load(eq(new PublicCodeCollector.Repository("owner","missing")),eq(false),anyLong()))
            .thenThrow(GitHubPublicClient.error("GITHUB_REPOSITORY_NOT_FOUND","공개 저장소를 찾을 수 없습니다."));
        mvc.perform(post(PATH).header("Authorization","Bearer "+token).contentType("application/json")
            .content(body("["+ONE+",{\"owner\":\"owner\",\"name\":\"missing\"}]")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.conceptTitle").value("엔터티"))
            .andExpect(jsonPath("$.data.repositories[0].matches[0].code.evidenceLine").value(2))
            .andExpect(jsonPath("$.data.repositories[0].matches[0].url").value("https://github.com/owner/repo/blob/"+"a".repeat(40)+"/src/Student.java#L1-L3"))
            .andExpect(jsonPath("$.data.repositories[1].errorCode").value("GITHUB_REPOSITORY_NOT_FOUND"));
    }
    @Test void returnsExplicitPartialNoMatchAndForwardsRefresh() throws Exception {
        var snapshot=new PublicCodeCollector.Snapshot("owner/repo","a".repeat(40),Instant.now(),40,
            List.of(new PublicCodeCollector.SourceFile("App.java","class App {}")),true,"일부 파일만 분석했습니다.");
        when(collector.load(any(),eq(true),anyLong())).thenReturn(new PublicCodeCollector.Loaded(snapshot,false));
        mvc.perform(post(PATH).header("Authorization","Bearer "+token).contentType("application/json")
            .content("{\"conceptCode\":\"DB-01-01-02\",\"repositories\":["+ONE+"],\"refresh\":true}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.repositories[0].partial").value(true))
            .andExpect(jsonPath("$.data.repositories[0].matches.length()").value(0));
        verify(collector).load(any(),eq(true),anyLong());
    }
    @Test void nonexistentConceptDoesNotCallGithub() throws Exception {
        mvc.perform(post(PATH).header("Authorization","Bearer "+token).contentType("application/json")
            .content("{\"conceptCode\":\"DB-99-99-99\",\"repositories\":["+ONE+"]}"))
            .andExpect(status().isNotFound());
        verifyNoInteractions(collector);
    }
}
