package com.codeitda.settings;

import com.codeitda.member.MemberService;
import com.codeitda.auth.AuthTokenService;
import com.codeitda.auth.SessionService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:settings;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop","auth.session-cleanup.enabled=false",
    "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="})
@AutoConfigureMockMvc
class SettingsIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired MemberService members;
    @Autowired JdbcTemplate jdbc;
    record User(long id,String token) {}
    User user() throws Exception {
        String email=java.util.UUID.randomUUID()+"@example.invalid";
        var member=members.register(email,"SettingsPassword123!","settings-test");
        var result=mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request","web").contentType("application/json")
            .content("{\"email\":\""+email+"\",\"password\":\"SettingsPassword123!\"}"))
            .andExpect(status().isOk()).andReturn().getResponse();
        return new User(member.getId(),JsonPath.read(result.getContentAsString(),"$.data.accessToken"));
    }
    @Test void readsDefaultsWithoutWritingAndPersistsOnlyCurrentMember() throws Exception {
        var one=user(); var two=user();
        mvc.perform(get("/api/v1/members/me/settings").header("Authorization","Bearer "+one.token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.conceptFilter").value("all")).andExpect(jsonPath("$.data.statisticsDays").value(90));
        assertEquals(0,jdbc.queryForObject("select count(*) from member_settings where member_id=?",Integer.class,one.id));
        mvc.perform(put("/api/v1/members/me/settings").header("Authorization","Bearer "+one.token).contentType("application/json")
            .content("{\"conceptFilter\":\"remaining\",\"statisticsDays\":30,\"memberId\":"+two.id+"}"))
            .andExpect(status().isOk());
        mvc.perform(get("/api/v1/members/me/settings").header("Authorization","Bearer "+one.token))
            .andExpect(jsonPath("$.data.conceptFilter").value("remaining")).andExpect(jsonPath("$.data.statisticsDays").value(30));
        mvc.perform(get("/api/v1/members/me/settings").header("Authorization","Bearer "+two.token))
            .andExpect(jsonPath("$.data.conceptFilter").value("all")).andExpect(jsonPath("$.data.statisticsDays").value(90));
    }
    @Test void rejectsAnonymousAndInvalidValuesWithoutOverwriting() throws Exception {
        mvc.perform(get("/api/v1/members/me/settings")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/members/me/settings").contentType("application/json").content("{}"))
            .andExpect(status().isUnauthorized());
        var user=user();
        for(String body:new String[]{"{}","{\"conceptFilter\":\"all\",\"statisticsDays\":31}","{\"conceptFilter\":\"bad\",\"statisticsDays\":90}","{\"conceptFilter\":\"all\",\"statisticsDays\":null}"})
            mvc.perform(put("/api/v1/members/me/settings").header("Authorization","Bearer "+user.token).contentType("application/json").content(body))
                .andExpect(status().isBadRequest());
        assertEquals(0,jdbc.queryForObject("select count(*) from member_settings where member_id=?",Integer.class,user.id));
    }
    @Test void repeatedSavesReplaceOneRowAndDefaultResetPreservesLearningData() throws Exception {
        var user=user();
        int records=jdbc.queryForObject("select count(*) from concept_learning_records",Integer.class);
        for(String filter:new String[]{"completed","remaining","all"})
            mvc.perform(put("/api/v1/members/me/settings").header("Authorization","Bearer "+user.token).contentType("application/json")
                .content("{\"conceptFilter\":\""+filter+"\",\"statisticsDays\":90}"))
                .andExpect(status().isOk());
        assertEquals(1,jdbc.queryForObject("select count(*) from member_settings where member_id=?",Integer.class,user.id));
        assertEquals(records,jdbc.queryForObject("select count(*) from concept_learning_records",Integer.class));
    }
}
