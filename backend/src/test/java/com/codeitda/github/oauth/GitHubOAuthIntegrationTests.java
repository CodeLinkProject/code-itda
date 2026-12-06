package com.codeitda.github.oauth;

import com.codeitda.auth.SessionService;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:github-oauth;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop","JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
    "github.oauth.client-id=test-client","github.oauth.client-secret=test-secret","auth.session-cleanup.enabled=false"
})
@AutoConfigureMockMvc
class GitHubOAuthIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired SessionService sessions;
    @MockitoBean GitHubOAuthProvider provider;
    private static final String PASSWORD="StrongPassword123!";
    record User(long id,String email,String token,Cookie refresh) {}
    record Flow(String state,Cookie browser) {}
    @BeforeEach void setup() {
        when(provider.authorizationUrl(any())).thenAnswer(call->"https://github.com/login/oauth/authorize?state="+((GitHubOAuthFlowStore.Started)call.getArgument(0)).state());
    }
    User user() throws Exception {
        String email=UUID.randomUUID()+"@example.com";
        String payload="{\"email\":\""+email+"\",\"password\":\""+PASSWORD+"\",\"nickname\":\"original\"}";
        String profile=mvc.perform(post("/api/v1/auth/signup").header("X-CodeItda-Request","web").contentType("application/json").content(payload))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var login=mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request","web").contentType("application/json").content(payload))
            .andExpect(status().isOk()).andReturn().getResponse();
        return new User(((Number)JsonPath.read(profile,"$.data.memberId")).longValue(),email,JsonPath.read(login.getContentAsString(),"$.data.accessToken"),cookie(login,"codeitda_refresh"));
    }
    Cookie cookie(MockHttpServletResponse response,String name) {
        String header=response.getHeaders("Set-Cookie").stream().filter(h->h.startsWith(name+"=")).findFirst().orElseThrow();
        return new Cookie(name,header.split(";",2)[0].split("=",2)[1]);
    }
    Flow start(User user) throws Exception {
        var request=post(user==null?"/api/v1/auth/github/start":"/api/v1/members/me/github/authorization").header("X-CodeItda-Request","web");
        if(user!=null) request.header("Authorization","Bearer "+user.token());
        var response=mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse();
        String url=JsonPath.read(response.getContentAsString(),"$.data.authorizationUrl");
        assertTrue(response.getHeaders("Set-Cookie").stream().anyMatch(h->h.contains("codeitda_github_flow=") && h.contains("SameSite=Lax") && h.contains("HttpOnly")));
        return new Flow(url.substring(url.indexOf("state=")+6),cookie(response,"codeitda_github_flow"));
    }
    MockHttpServletResponse callback(Flow flow,String code) throws Exception {
        return mvc.perform(get("/api/v1/auth/github/callback").param("state",flow.state()).param("code",code).cookie(flow.browser()))
            .andExpect(status().isFound()).andReturn().getResponse();
    }
    void provider(String code,long id,String login) {
        when(provider.exchange(eq(code),anyString())).thenReturn(new GitHubOAuthProvider.Authorization(new GitHubOAuthProvider.Profile(id,login),"token-"+code));
    }

    @Test void browserMismatchAndReplayNeverExchangeCodeTwice() throws Exception {
        User user=user();provider("link",101,"student");Flow flow=start(user);
        mvc.perform(get("/api/v1/auth/github/callback").param("state",flow.state()).param("code","link")
            .cookie(new Cookie("codeitda_github_flow","wrong-browser")))
            .andExpect(redirectedUrl("http://127.0.0.1:5173/auth/github/result?error=GITHUB_OAUTH_STATE_INVALID"));
        verify(provider,never()).exchange(anyString(),anyString());
        assertTrue(callback(flow,"link").getHeader("Location").endsWith("status=linked"));
        assertTrue(callback(flow,"link").getHeader("Location").endsWith("error=GITHUB_OAUTH_STATE_INVALID"));
        verify(provider,times(1)).exchange(eq("link"),anyString());
    }
    @Test void linksExistingMemberAndRejectsCrossAccountConnection() throws Exception {
        User first=user(),second=user();provider("first",102,"student");provider("second",102,"student");
        callback(start(first),"first");
        assertTrue(callback(start(second),"second").getHeader("Location").endsWith("error=GITHUB_ALREADY_LINKED"));
        mvc.perform(get("/api/v1/members/me/github").header("Authorization","Bearer "+first.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.connected").value(true)).andExpect(jsonPath("$.data.githubUserId").value(102));
        mvc.perform(get("/api/v1/members/me/github").header("Authorization","Bearer "+second.token()))
            .andExpect(jsonPath("$.data.connected").value(false));
        assertEquals(1,jdbc.queryForObject("select count(*) from github_identities where github_user_id=102",Integer.class));
    }
    @Test void providerIdSurvivesRenameAndSocialLoginUsesRefreshCookieNotUrlTokens() throws Exception {
        User user=user();provider("before",103,"before-name");callback(start(user),"before");
        provider("after",103,"after-name");
        var response=callback(start(null),"after");
        assertEquals("http://127.0.0.1:5173/auth/github/result?status=login",response.getHeader("Location"));
        String body=mvc.perform(post("/api/v1/auth/refresh").header("X-CodeItda-Request","web").cookie(cookie(response,"codeitda_refresh")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token=JsonPath.read(body,"$.data.accessToken");
        mvc.perform(get("/api/v1/members/me").header("Authorization","Bearer "+token))
            .andExpect(jsonPath("$.data.memberId").value(user.id())).andExpect(jsonPath("$.data.email").value(user.email()));
        assertEquals("after-name",jdbc.queryForObject("select github_login from github_identities where github_user_id=103",String.class));
        verify(provider,never()).verifiedEmail(anyString());
    }
    @Test void verifiedEmailCollisionNeverAutomaticallyLinksAccounts() throws Exception {
        User user=user();provider("collision",104,"other-github");when(provider.verifiedEmail("token-collision")).thenReturn(user.email());
        var response=callback(start(null),"collision");
        assertTrue(response.getHeader("Location").endsWith("error=GITHUB_EXISTING_EMAIL_REQUIRES_LINK"));
        assertEquals(0,jdbc.queryForObject("select count(*) from github_identities where github_user_id=104",Integer.class));
        assertTrue(response.getHeaders("Set-Cookie").stream().noneMatch(h->h.startsWith("codeitda_refresh=")));
    }
    @Test void newGithubSignupUsesServerVerifiedEmailCreatesLocalPasswordAndConsumesTicket() throws Exception {
        String email=UUID.randomUUID()+"@example.com";
        provider("signup",105,"new-student");when(provider.verifiedEmail("token-signup")).thenReturn(email);
        var response=callback(start(null),"signup");
        assertEquals("http://127.0.0.1:5173/auth/github/register",response.getHeader("Location"));
        Cookie enrollment=cookie(response,"codeitda_github_enroll");
        mvc.perform(get("/api/v1/auth/github/registration").cookie(enrollment))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.email").value(email));
        String payload="{\"password\":\""+PASSWORD+"\",\"nickname\":\"new\",\"email\":\"spoofed@example.com\"}";
        String registered=mvc.perform(post("/api/v1/auth/github/registration").header("X-CodeItda-Request","web")
            .cookie(enrollment).contentType("application/json").content(payload))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String token=JsonPath.read(registered,"$.data.accessToken");
        mvc.perform(get("/api/v1/members/me").header("Authorization","Bearer "+token)).andExpect(jsonPath("$.data.email").value(email));
        mvc.perform(post("/api/v1/auth/github/registration").header("X-CodeItda-Request","web").cookie(enrollment)
            .contentType("application/json").content(payload)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request","web").contentType("application/json")
            .content("{\"email\":\""+email+"\",\"password\":\""+PASSWORD+"\"}")).andExpect(status().isOk());
        assertEquals(1,jdbc.queryForObject("select count(*) from github_identities where github_user_id=105",Integer.class));
    }
    @Test void revokedSessionCannotFinishAccountLink() throws Exception {
        User user=user();provider("revoked",106,"student");Flow flow=start(user);
        sessions.logout(user.refresh().getValue());
        assertTrue(callback(flow,"revoked").getHeader("Location").endsWith("error=GITHUB_LINK_SESSION_EXPIRED"));
        assertEquals(0,jdbc.queryForObject("select count(*) from github_identities where github_user_id=106",Integer.class));
    }
    @Test void unlinkChecksPasswordAndRevokesAllOwnSessions() throws Exception {
        User user=user();provider("unlink",107,"student");callback(start(user),"unlink");sessions.create(user.id());
        mvc.perform(delete("/api/v1/members/me/github").header("Authorization","Bearer "+user.token()).contentType("application/json")
            .content("{\"currentPassword\":\"WrongPassword!\"}")).andExpect(status().isBadRequest());
        assertEquals(1,jdbc.queryForObject("select count(*) from github_identities where github_user_id=107",Integer.class));
        mvc.perform(delete("/api/v1/members/me/github").header("Authorization","Bearer "+user.token()).contentType("application/json")
            .content("{\"currentPassword\":\""+PASSWORD+"\"}"))
            .andExpect(status().isNoContent()).andExpect(header().string("Set-Cookie",containsString("Max-Age=0")));
        assertEquals(0,jdbc.queryForObject("select count(*) from github_identities where github_user_id=107",Integer.class));
        assertEquals(0,jdbc.queryForObject("select count(*) from auth_sessions where member_id=? and revoked_at is null",Integer.class,user.id()));
        mvc.perform(get("/api/v1/members/me").header("Authorization","Bearer "+user.token())).andExpect(status().isUnauthorized());
    }
    @Test void protectsStartLinkAndHandlesProviderDenialWithoutExchange() throws Exception {
        mvc.perform(post("/api/v1/auth/github/start")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/members/me/github/authorization")).andExpect(status().isUnauthorized());
        Flow flow=start(null);
        mvc.perform(get("/api/v1/auth/github/callback").param("state",flow.state()).param("error","access_denied").cookie(flow.browser()))
            .andExpect(redirectedUrl("http://127.0.0.1:5173/auth/github/result?error=GITHUB_AUTHORIZATION_DENIED"));
        verify(provider,never()).exchange(anyString(),anyString());
    }
    @Test void socialLoginReplacesThePriorBrowserRefreshSession() throws Exception {
        User user=user();provider("initial",108,"student");callback(start(user),"initial");
        var start=mvc.perform(post("/api/v1/auth/github/start").header("X-CodeItda-Request","web").cookie(user.refresh()))
            .andExpect(status().isOk()).andReturn().getResponse();
        String url=JsonPath.read(start.getContentAsString(),"$.data.authorizationUrl");
        provider("replacement",108,"student");
        var response=callback(new Flow(url.substring(url.indexOf("state=")+6),cookie(start,"codeitda_github_flow")),"replacement");
        mvc.perform(post("/api/v1/auth/refresh").header("X-CodeItda-Request","web").cookie(user.refresh()))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh").header("X-CodeItda-Request","web").cookie(cookie(response,"codeitda_refresh")))
            .andExpect(status().isOk());
    }
}
