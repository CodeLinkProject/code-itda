package com.codeitda.github.repository;

import com.codeitda.github.oauth.*;
import com.codeitda.auth.SessionService;
import com.codeitda.global.ApiException;
import com.jayway.jsonpath.JsonPath;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:github-repositories;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop","JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
    "auth.session-cleanup.enabled=false"
})
@AutoConfigureMockMvc
@Sql(scripts="file:../database/004_concept_seed.sql",config=@org.springframework.test.context.jdbc.SqlConfig(encoding="UTF-8"))
class GitHubRepositoryIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired GitHubIdentityService identities;
    @Autowired SessionService sessions;
    @Autowired JwtDecoder decoder;
    @MockitoBean GitHubPublicClient github;
    @Autowired GitHubRepositoryService repositories;
    private static final String SAVED="/api/v1/members/me/github/repository-selections";
    private static final String DIRECTORY="/api/v1/members/me/github/repositories";
    private static final String PASSWORD="StrongPassword123!";
    record User(long id,long githubId,String owner,String token) {}
    User user(boolean connect) throws Exception {
        String payload="{\"email\":\""+UUID.randomUUID()+"@example.com\",\"password\":\""+PASSWORD+"\",\"nickname\":\"test\"}";
        String profile=mvc.perform(post("/api/v1/auth/signup").header("X-CodeItda-Request","web").contentType("application/json").content(payload))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id=((Number)JsonPath.read(profile,"$.data.memberId")).longValue();
        String login=mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request","web").contentType("application/json").content(payload))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token=JsonPath.read(login,"$.data.accessToken");
        User user=new User(id,1000+id,"owner"+id,token);
        if(connect) identities.link(id,decoder.decode(token).getClaimAsString("sid"),new GitHubOAuthProvider.Profile(user.githubId(),user.owner()));
        return user;
    }
    Map<String,Object> metadata(User user,long repositoryId,String name) {
        return Map.of("id",repositoryId,"owner",Map.of("id",user.githubId(),"login",user.owner()),"name",name,"private",false,"language","Java");
    }
    void repository(User user,long id,String name) { when(github.get("/repos/{owner}/{repo}",user.owner(),name)).thenReturn(metadata(user,id,name)); }
    String body(User user,String... names) {
        return "{\"repositories\":["+Arrays.stream(names).map(name->"{\"owner\":\""+user.owner()+"\",\"name\":\""+name+"\"}").reduce((a,b)->a+","+b).orElse("")+"]}";
    }
    String save(User user,String... names) throws Exception {
        return mvc.perform(put(SAVED).header("Authorization","Bearer "+user.token()).contentType("application/json").content(body(user,names)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
    @Test void protectsEndpointsAndAllowsEmptyUnconnectedState() throws Exception {
        mvc.perform(get(SAVED)).andExpect(status().isUnauthorized());
        mvc.perform(get(DIRECTORY)).andExpect(status().isUnauthorized());
    }
    @Test void savesTwoIdempotentlyAndKeepsMembersSeparate() throws Exception {
        User first=user(true),second=user(true);
        repository(first,10,"first");repository(first,11,"second");
        String before=save(first,"first","second");
        String after=save(first,"first","second");
        assertEquals((String)JsonPath.read(before,"$.data.repositories[0].selectedAt"),(String)JsonPath.read(after,"$.data.repositories[0].selectedAt"));
        mvc.perform(get(SAVED).header("Authorization","Bearer "+second.token())).andExpect(jsonPath("$.data.repositories.length()").value(0));
        mvc.perform(put(SAVED).header("Authorization","Bearer "+second.token()).contentType("application/json").content(body(first,"first")))
            .andExpect(status().isConflict());
        mvc.perform(get(SAVED).header("Authorization","Bearer "+first.token())).andExpect(jsonPath("$.data.repositories.length()").value(2));
    }
    @Test void invalidOrFailedValidationNeverReplacesExistingSelection() throws Exception {
        User user=user(true);repository(user,20,"old");save(user,"old");
        var privateRepository=new HashMap<>(metadata(user,21,"private"));privateRepository.put("private",true);
        when(github.get("/repos/{owner}/{repo}",user.owner(),"private")).thenReturn(privateRepository);
        mvc.perform(put(SAVED).header("Authorization","Bearer "+user.token()).contentType("application/json").content(body(user,"old","private")))
            .andExpect(status().isConflict());
        for(String invalid:new String[]{"{\"repositories\":null}","{\"repositories\":[null]}",body(user,"old","old"),body(user,"one","two","three")}) {
            mvc.perform(put(SAVED).header("Authorization","Bearer "+user.token()).contentType("application/json").content(invalid)).andExpect(status().isBadRequest());
        }
        when(github.get("/repos/{owner}/{repo}",user.owner(),"failure"))
            .thenThrow(new ApiException(HttpStatus.BAD_GATEWAY,"GITHUB_UNAVAILABLE","temporary"));
        mvc.perform(put(SAVED).header("Authorization","Bearer "+user.token()).contentType("application/json").content(body(user,"failure")))
            .andExpect(status().isBadGateway());
        mvc.perform(get(SAVED).header("Authorization","Bearer "+user.token())).andExpect(jsonPath("$.data.repositories[0].name").value("old"));
    }
    @Test void savedReferenceRevalidatesRepositoryIdentityAndMemberOwnership() throws Exception {
        User user = user(true);
        User other = user(true);
        repository(user, 30, "repo");
        save(user, "repo");
        assertEquals(user.owner() + "/repo", repositories.resolveSaved(user.id(), 30));
        assertEquals(HttpStatus.NOT_FOUND,
            assertThrows(ApiException.class, () -> repositories.resolveSaved(other.id(), 30)).status);
        when(github.get("/repos/{owner}/{repo}", user.owner(), "repo")).thenReturn(metadata(user, 999, "repo"));
        assertEquals(HttpStatus.CONFLICT,
            assertThrows(ApiException.class, () -> repositories.resolveSaved(user.id(), 30)).status);
    }
    @Test void clearingAndUnlinkingRemoveSavedChoices() throws Exception {
        User user=user(true);repository(user,40,"repo");save(user,"repo");save(user);
        mvc.perform(get(SAVED).header("Authorization","Bearer "+user.token())).andExpect(jsonPath("$.data.repositories.length()").value(0));
        save(user,"repo");
        long identityId=jdbc.queryForObject("select id from github_identities where member_id=?",Long.class,user.id());
        identities.unlink(user.id(),PASSWORD);
        assertEquals(0,jdbc.queryForObject("select count(*) from github_repository_selections where identity_id=?",Integer.class,identityId));
    }
    @Test void concurrentSavesStayWithinTwoRepositoryLimit() throws Exception {
        User user=user(true);
        for(int i=1;i<=4;i++) repository(user,50+i,"repo"+i);
        var executor=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var start=new java.util.concurrent.CountDownLatch(1);
            var a=executor.submit(()->{start.await();return save(user,"repo1","repo2");});
            var b=executor.submit(()->{start.await();return save(user,"repo3","repo4");});
            start.countDown();a.get(15,java.util.concurrent.TimeUnit.SECONDS);b.get(15,java.util.concurrent.TimeUnit.SECONDS);
            var ids=jdbc.queryForList("select s.github_repository_id from github_repository_selections s join github_identities i on i.id=s.identity_id where i.member_id=? order by s.github_repository_id",Long.class,user.id());
            assertTrue(ids.equals(List.of(51L,52L)) || ids.equals(List.of(53L,54L)),ids.toString());
        } finally {executor.shutdownNow();}
    }
    @Test void changedConnectionDuringValidationCannotReceiveOldSelection() throws Exception {
        User user=user(true);
        when(github.get("/repos/{owner}/{repo}",user.owner(),"repo")).thenAnswer(call->{
            identities.unlink(user.id(),PASSWORD);
            var fresh=sessions.create(user.id());
            identities.link(user.id(),fresh.session().getSessionKey(),new GitHubOAuthProvider.Profile(user.githubId()+10000,"new-owner"));
            return metadata(user,60,"repo");
        });
        mvc.perform(put(SAVED).header("Authorization","Bearer "+user.token()).contentType("application/json").content(body(user,"repo")))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GITHUB_CONNECTION_CHANGED"));
        assertEquals(0,jdbc.queryForObject("select count(*) from github_repository_selections s join github_identities i on i.id=s.identity_id where i.member_id=?",Integer.class,user.id()));
    }
}
