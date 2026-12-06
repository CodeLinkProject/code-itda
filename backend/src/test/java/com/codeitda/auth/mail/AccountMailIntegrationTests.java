package com.codeitda.auth.mail;

import com.codeitda.global.ApiException;
import com.codeitda.member.MemberService;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:mail;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop","auth.session-cleanup.enabled=false",
    "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
@AutoConfigureMockMvc
class AccountMailIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired MemberService members;
    @Autowired AccountMailService mail;
    @Autowired JdbcTemplate jdbc;
    @Autowired MailTokenCleanup cleanup;
    @MockitoBean AccountMailDelivery delivery;
    @MockitoBean MailRequestLimiter limits;
    static final String OLD="OriginalPassword123!", NEXT="ReplacementPassword456!";
    record User(long id,String email,String access) {}
    @BeforeEach void setup() { when(delivery.enabled()).thenReturn(true); when(delivery.mode()).thenReturn("local"); }
    User user() throws Exception {
        String email=UUID.randomUUID()+"@example.invalid";
        var member=members.register(email,OLD,"mail-test");
        return new User(member.getId(),email,login(email,OLD));
    }
    String login(String email,String password) throws Exception {
        var response=mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request","web")
            .contentType("application/json").content("{\"email\":\""+email+"\",\"password\":\""+password+"\"}"))
            .andExpect(status().isOk()).andReturn().getResponse();
        return JsonPath.read(response.getContentAsString(),"$.data.accessToken");
    }
    String issue(User user,String purpose) {
        var link=org.mockito.ArgumentCaptor.forClass(String.class);
        clearInvocations(delivery);
        if(purpose.equals("VERIFY_EMAIL")) mail.requestVerification(user.id); else mail.requestReset(user.email);
        verify(delivery).send(eq(user.email),eq(purpose),link.capture());
        return link.getValue().split("#token=",2)[1];
    }
    @Test void verificationIsPurposeBoundSingleUseAndStoresOnlyHash() throws Exception {
        var user=user(); String token=issue(user,"VERIFY_EMAIL");
        assertNotEquals(token,jdbc.queryForObject("select hash from account_mail_tokens where member_id=?",String.class,user.id));
        assertThrows(ApiException.class,()->mail.reset(token,NEXT));
        mail.verify(token);
        assertTrue(mail.status(user.id).verified());
        assertThrows(ApiException.class,()->mail.verify(token));
        mvc.perform(get("/api/v1/members/me").header("Authorization","Bearer "+user.access)).andExpect(status().isOk());
    }
    @Test void resetRevokesAllOwnSessionsAndKeepsOtherMembers() throws Exception {
        var user=user(); var other=user(); String second=login(user.email,OLD);
        String token=issue(user,"RESET_PASSWORD");
        mvc.perform(post("/api/v1/auth/password-reset/confirm").header("X-CodeItda-Request","web")
            .contentType("application/json").content("{\"token\":\""+token+"\",\"newPassword\":\""+NEXT+"\"}"))
            .andExpect(status().isNoContent()).andExpect(header().string("Set-Cookie",org.hamcrest.Matchers.containsString("Max-Age=0")));
        for(String access:new String[]{user.access,second}) mvc.perform(get("/api/v1/members/me").header("Authorization","Bearer "+access)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/members/me").header("Authorization","Bearer "+other.access)).andExpect(status().isOk());
        assertThrows(ApiException.class,()->members.authenticate(user.email,OLD));
        login(user.email,NEXT);
        assertThrows(ApiException.class,()->mail.reset(token,"AnotherPassword789!"));
    }
    @Test void expiredReplacedAndCredentialStaleLinksAreRejected() throws Exception {
        var user=user(); String old=issue(user,"RESET_PASSWORD"),latest=issue(user,"RESET_PASSWORD");
        assertThrows(ApiException.class,()->mail.reset(old,NEXT));
        jdbc.update("update account_mail_tokens set expires_at=? where hash=?",java.sql.Timestamp.from(Instant.now().minusSeconds(1)),AccountMailService.hash(latest));
        assertThrows(ApiException.class,()->mail.reset(latest,NEXT));
        String stale=issue(user,"VERIFY_EMAIL");
        members.updatePassword(user.id,OLD,NEXT);
        assertThrows(ApiException.class,()->mail.verify(stale));
    }
    @Test void samePasswordDoesNotConsumeLinkAndDeliveryFailurePreservesPreviousLink() throws Exception {
        var user=user(); String token=issue(user,"RESET_PASSWORD");
        assertThrows(ApiException.class,()->mail.reset(token,OLD));
        doThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE,"MAIL_DELIVERY_FAILED","failed"))
            .when(delivery).send(eq(user.email),eq("RESET_PASSWORD"),anyString());
        assertThrows(ApiException.class,()->mail.requestReset(user.email));
        mail.reset(token,NEXT);
    }
    @Test void publicResetRequestNeverReturnsAccountExistenceAndRequiresBrowserHeader() throws Exception {
        var user=user(); String existing=resetRequest(user.email),unknown=resetRequest(UUID.randomUUID()+"@example.invalid");
        assertEquals(existing,unknown); assertFalse(existing.contains("token"));
        verify(delivery,times(1)).send(eq(user.email),eq("RESET_PASSWORD"),anyString());
        mvc.perform(post("/api/v1/auth/password-reset/request").contentType("application/json").content("{\"email\":\""+user.email+"\"}"))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/members/me/email-verification")).andExpect(status().isUnauthorized());
    }
    String resetRequest(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/password-reset/request").header("X-CodeItda-Request","web")
            .contentType("application/json").content("{\"email\":\""+email+"\"}"))
            .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
    }
    @Test void concurrentResetHasExactlyOneWinner() throws Exception {
        var user=user(); String token=issue(user,"RESET_PASSWORD");
        var executor=java.util.concurrent.Executors.newFixedThreadPool(2);
        var start=new java.util.concurrent.CountDownLatch(1);
        try {
            var tasks=new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
            for(int i=0;i<2;i++) tasks.add(executor.submit(()->{ start.await(); try { mail.reset(token,NEXT); return true; } catch(ApiException ex) { return false; } }));
            start.countDown(); int wins=0;
            for(var task:tasks) if(task.get(10,java.util.concurrent.TimeUnit.SECONDS)) wins++;
            assertEquals(1,wins); login(user.email,NEXT);
        } finally { executor.shutdownNow(); }
    }
    @Test void invalidPasswordAndWrongTokenDoNotChangeAccount() throws Exception {
        var user=user(); String token=issue(user,"RESET_PASSWORD");
        mvc.perform(post("/api/v1/auth/password-reset/confirm").header("X-CodeItda-Request","web")
            .contentType("application/json").content("{\"token\":\""+token+"\",\"newPassword\":\"short\"}"))
            .andExpect(status().isBadRequest());
        assertThrows(ApiException.class,()->mail.verify("x".repeat(43)));
        mail.reset(token,NEXT);
    }
    @Test void cleanupDeletesExpiredRecordsAndKeepsLiveLink() throws Exception {
        var user=user(); String expired=issue(user,"RESET_PASSWORD"),live=issue(user,"VERIFY_EMAIL");
        jdbc.update("update account_mail_tokens set expires_at=? where hash=?",java.sql.Timestamp.from(Instant.now().minusSeconds(10)),AccountMailService.hash(expired));
        assertTrue(cleanup.purgeExpired()>=1);
        assertEquals(0,jdbc.queryForObject("select count(*) from account_mail_tokens where hash=?",Integer.class,AccountMailService.hash(expired)));
        mail.verify(live);
    }
}
