package com.codeitda.member;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:member;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
    "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop",
    "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
@AutoConfigureMockMvc
class MemberIntegrationTests {
    private static final String OLD = "StrongPassword123!";
    private static final String NEW = "NewStrongPassword456!";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired MemberService members;
    @Autowired MemberAccountService accounts;
    @Autowired org.springframework.transaction.support.TransactionTemplate transactions;
    record User(String email, String token, String refresh) {}
    User user() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/v1/auth/signup").header("X-CodeItda-Request", "web")
            .contentType("application/json").content("{\"email\":\"" + email + "\",\"password\":\"" + OLD + "\",\"nickname\":\"original\"}"))
            .andExpect(status().isCreated());
        return login(email, OLD);
    }
    User login(String email, String password) throws Exception {
        var response = mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request", "web")
            .contentType("application/json").content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isOk()).andReturn().getResponse();
        return new User(email, JsonPath.read(response.getContentAsString(), "$.data.accessToken"),
            response.getHeader("Set-Cookie").split(";")[0].split("=", 2)[1]);
    }
    org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder password(User user, String current, String next) {
        return put("/api/v1/members/me/password").header("Authorization", "Bearer " + user.token())
            .contentType("application/json").content("{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}");
    }
    void active(User user) throws Exception {
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + user.token())).andExpect(status().isOk());
    }

    @Test void profileUpdatesOnlyCurrentMemberAndOnlyNickname() throws Exception {
        User first = user(), second = user();
        long secondId = jdbc.queryForObject("select id from members where email=?", Long.class, second.email());
        mvc.perform(patch("/api/v1/members/me").header("Authorization", "Bearer " + first.token())
            .contentType("application/json").content("{\"nickname\":\"  새 닉네임  \",\"memberId\":" + secondId + ",\"email\":\"changed@example.com\",\"passwordHash\":\"bad\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("새 닉네임"))
            .andExpect(jsonPath("$.data.email").value(first.email()))
            .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + second.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("original"));
        login(first.email(), OLD);
    }

    @Test void rejectsAnonymousAndInvalidProfileWithoutMutation() throws Exception {
        mvc.perform(patch("/api/v1/members/me").contentType("application/json").content("{\"nickname\":\"new\"}"))
            .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/members/me/password").contentType("application/json").content("{}"))
            .andExpect(status().isUnauthorized());
        User user = user();
        for (String nickname : new String[] {"", "   ", "a".repeat(31)}) {
            mvc.perform(patch("/api/v1/members/me").header("Authorization", "Bearer " + user.token())
                .contentType("application/json").content("{\"nickname\":\"" + nickname + "\"}"))
                .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + user.token()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("original"));
    }

    @Test void passwordValidationFailuresPreservePasswordAndSessions() throws Exception {
        User first = user(), second = login(first.email(), OLD);
        String before = jdbc.queryForObject("select password_hash from members where email=?", String.class, first.email());
        mvc.perform(password(first, "WrongPassword!", NEW)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INCORRECT_CURRENT_PASSWORD"));
        mvc.perform(password(first, OLD, OLD)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("PASSWORD_UNCHANGED"));
        for (String next : new String[] {"short", "a".repeat(65), "한글비밀번호123456", "          "}) {
            mvc.perform(password(first, OLD, next)).andExpect(status().isBadRequest());
        }
        active(first); active(second);
        assertEquals(before, jdbc.queryForObject("select password_hash from members where email=?", String.class, first.email()));
        mvc.perform(post("/api/v1/auth/refresh").header("X-CodeItda-Request", "web")
            .cookie(new Cookie("codeitda_refresh", second.refresh()))).andExpect(status().isOk());
    }

    @Test void passwordChangeHashesAndRevokesAllOwnSessionsButKeepsOtherMembers() throws Exception {
        User first = user(), second = login(first.email(), OLD), other = user();
        mvc.perform(password(first, OLD, NEW)).andExpect(status().isNoContent())
            .andExpect(content().string(""))
            .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")))
            .andExpect(header().string("Set-Cookie", containsString("Path=/api/v1/auth")))
            .andExpect(header().string("Set-Cookie", containsString("HttpOnly")));
        for (User revoked : new User[] {first, second}) {
            mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + revoked.token()))
                .andExpect(status().isUnauthorized());
            mvc.perform(post("/api/v1/auth/refresh").header("X-CodeItda-Request", "web")
                .cookie(new Cookie("codeitda_refresh", revoked.refresh()))).andExpect(status().isUnauthorized());
        }
        active(other);
        mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request", "web")
            .contentType("application/json").content("{\"email\":\"" + first.email() + "\",\"password\":\"" + OLD + "\"}"))
            .andExpect(status().isUnauthorized());
        active(login(first.email(), NEW));
        String hash = jdbc.queryForObject("select password_hash from members where email=?", String.class, first.email());
        assertNotEquals(NEW, hash);
        assertTrue(passwords.matches(NEW, hash));
        assertFalse(passwords.matches(OLD, hash));
    }

    @Test void oldPasswordLoginCannotCreateSessionAfterConcurrentPasswordChange() throws Exception {
        User user = user();
        long id = jdbc.queryForObject("select id from members where email=?", Long.class, user.email());
        var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        var attempted = new java.util.concurrent.CountDownLatch(1);
        var result = new java.util.concurrent.atomic.AtomicReference<java.util.concurrent.Future<Integer>>();
        try {
            transactions.executeWithoutResult(status -> {
                members.lockForLearning(id);
                result.set(executor.submit(() -> {
                    attempted.countDown();
                    return mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request", "web")
                        .contentType("application/json").content("{\"email\":\"" + user.email() + "\",\"password\":\"" + OLD + "\"}"))
                        .andReturn().getResponse().getStatus();
                }));
                try {
                    assertTrue(attempted.await(5, java.util.concurrent.TimeUnit.SECONDS));
                    assertThrows(java.util.concurrent.TimeoutException.class,
                        () -> result.get().get(200, java.util.concurrent.TimeUnit.MILLISECONDS));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                accounts.changePassword(id, OLD, NEW);
            });
            assertEquals(401, result.get().get(10, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(0, jdbc.queryForObject("select count(*) from auth_sessions where member_id=? and revoked_at is null", Integer.class, id));
            active(login(user.email(), NEW));
        } finally { executor.shutdownNow(); }
    }
}
