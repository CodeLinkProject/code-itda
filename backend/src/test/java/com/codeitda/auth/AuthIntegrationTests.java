package com.codeitda.auth;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:auth;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "JWT_SECRET=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
@AutoConfigureMockMvc
class AuthIntegrationTests {
    @Autowired MockMvc mvc;
    @Test
    void signupLoginAndProtectedProfile() throws Exception {
        String signup = """
            {"email":"Student@Example.com","password":"StrongPassword123!","nickname":"student"}
            """;
        mvc.perform(post("/api/v1/auth/signup").header("X-CodeItda-Request", "web").contentType("application/json").content(signup))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.email").value("student@example.com"))
            .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
        mvc.perform(post("/api/v1/auth/signup").header("X-CodeItda-Request", "web").contentType("application/json").content(signup))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));
        mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request", "web").contentType("application/json").content("""
            {"email":"student@example.com","password":"wrong-password"}
            """)).andExpect(status().isUnauthorized());
        String body = mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request", "web").contentType("application/json").content("""
            {"email":"STUDENT@example.com","password":"StrongPassword123!"}
            """)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.data.accessToken");
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("student"));
    }
    @Test
    void rejectsAnonymousInvalidTokenAndInvalidInput() throws Exception {
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/members/me")).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer invalid"))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/signup").header("X-CodeItda-Request", "web").contentType("application/json").content("""
            {"email":"bad","password":"short","nickname":" "}
            """)).andExpect(status().isBadRequest());
    }

    record Tokens(String access, String refresh) {}
    private Tokens signedIn() throws Exception {
        String email = java.util.UUID.randomUUID() + "@example.com";
        String payload = "{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\",\"nickname\":\"test\"}";
        mvc.perform(post("/api/v1/auth/signup").header("X-CodeItda-Request", "web")
            .contentType("application/json").content(payload)).andExpect(status().isCreated());
        var response = mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request", "web")
            .contentType("application/json").content(payload)).andExpect(status().isOk()).andReturn().getResponse();
        org.junit.jupiter.api.Assertions.assertTrue(response.getHeader("Set-Cookie").contains("HttpOnly"));
        org.junit.jupiter.api.Assertions.assertTrue(response.getHeader("Set-Cookie").contains("SameSite=Strict"));
        return new Tokens(JsonPath.read(response.getContentAsString(), "$.data.accessToken"),
            response.getHeader("Set-Cookie").split(";")[0].split("=", 2)[1]);
    }
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder refresh(String token) {
        return post("/api/v1/auth/refresh").header("X-CodeItda-Request", "web")
            .cookie(new jakarta.servlet.http.Cookie("codeitda_refresh", token));
    }
    @Test
    void rotatesAndRevokesEntireSessionOnReplay() throws Exception {
        Tokens original = signedIn();
        var rotated = mvc.perform(refresh(original.refresh())).andExpect(status().isOk()).andReturn().getResponse();
        String next = rotated.getHeader("Set-Cookie").split(";")[0].split("=", 2)[1];
        org.junit.jupiter.api.Assertions.assertNotEquals(original.refresh(), next);
        String nextAccess = JsonPath.read(rotated.getContentAsString(), "$.data.accessToken");
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + nextAccess)).andExpect(status().isOk());
        mvc.perform(refresh(original.refresh())).andExpect(status().isUnauthorized());
        mvc.perform(refresh(next)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + nextAccess)).andExpect(status().isUnauthorized());
    }
    @Test
    void logoutRevokesRefreshAndAccessAndIsIdempotent() throws Exception {
        Tokens original = signedIn();
        mvc.perform(post("/api/v1/auth/logout").header("X-CodeItda-Request", "web")
            .cookie(new jakarta.servlet.http.Cookie("codeitda_refresh", original.refresh())))
            .andExpect(status().isNoContent()).andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
        mvc.perform(refresh(original.refresh())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + original.access())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/logout").header("X-CodeItda-Request", "web")).andExpect(status().isNoContent());
    }
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Test
    void expiredSessionAndUnknownTokenAreRejected() throws Exception {
        Tokens original = signedIn();
        mvc.perform(refresh("unknown-token")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + original.access())).andExpect(status().isOk());
        String hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
            .digest(original.refresh().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        org.junit.jupiter.api.Assertions.assertEquals(1, jdbc.queryForObject(
            "select count(*) from refresh_tokens where token_hash = ?", Integer.class, hash));
        jdbc.update("update auth_sessions set expires_at = ? where current_hash = ?",
            java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(60)), hash);
        mvc.perform(refresh(original.refresh())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + original.access())).andExpect(status().isUnauthorized());
    }
    @Test
    void crossSiteFormCannotLoginRefreshOrLogout() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType("application/json").content("{}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/logout")).andExpect(status().isForbidden());
    }

    @Test
    void simultaneousRefreshAllowsOnlyOneRotation() throws Exception {
        Tokens original = signedIn();
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var start = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Callable<Integer> action = () -> {
                start.await();
                return mvc.perform(refresh(original.refresh())).andReturn().getResponse().getStatus();
            };
            var first = executor.submit(action);
            var second = executor.submit(action);
            start.countDown();
            var statuses = new java.util.ArrayList<>(java.util.List.of(
                first.get(10, java.util.concurrent.TimeUnit.SECONDS),
                second.get(10, java.util.concurrent.TimeUnit.SECONDS)));
            java.util.Collections.sort(statuses);
            org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of(200, 401), statuses);
            mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + original.access()))
                .andExpect(status().isUnauthorized());
        } finally { executor.shutdownNow(); }
    }
    @Autowired org.springframework.security.oauth2.jwt.JwtDecoder decoder;
    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder encoder;
    @Test
    void expiredAndTamperedAccessTokensAreRejected() throws Exception {
        Tokens original = signedIn();
        var valid = decoder.decode(original.access());
        var claims = org.springframework.security.oauth2.jwt.JwtClaimsSet.builder()
            .issuer("code-itda").subject(valid.getSubject()).claim("sid", valid.getClaimAsString("sid"))
            .issuedAt(java.time.Instant.now().minusSeconds(600))
            .expiresAt(java.time.Instant.now().minusSeconds(300)).build();
        String expired = encoder.encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(
            org.springframework.security.oauth2.jwt.JwsHeader.with(
                org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + expired)).andExpect(status().isUnauthorized());
        String[] parts = original.access().split("[.]");
        char first = parts[2].charAt(0);
        String tampered = parts[0] + "." + parts[1] + "." + (first == 'A' ? "B" : "A") + parts[2].substring(1);
        mvc.perform(get("/api/v1/members/me").header("Authorization", "Bearer " + tampered)).andExpect(status().isUnauthorized());
    }
    @Test
    void limitsNormalizedLoginFailuresReturnsRetryAfterAndIgnoresSpoofedForwardedAddress() throws Exception {
        String email = java.util.UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/v1/auth/signup").header("X-CodeItda-Request", "web")
            .contentType("application/json").content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\",\"nickname\":\"test\"}"))
            .andExpect(status().isCreated());
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request", "web")
                .header("X-Forwarded-For", "203.0.113." + i)
                .with(request -> { request.setRemoteAddr("198.51.100.30"); return request; })
                .contentType("application/json").content("{\"email\":\"" + email.toUpperCase(java.util.Locale.ROOT) + "\",\"password\":\"WrongPassword123!\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }
        mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request", "web")
            .header("X-Forwarded-For", "203.0.113.99")
            .with(request -> { request.setRemoteAddr("198.51.100.30"); return request; })
            .contentType("application/json").content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
            .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("LOGIN_RATE_LIMITED"))
            .andExpect(header().string("Retry-After", org.hamcrest.Matchers.matchesPattern("[1-9][0-9]*")))
            .andExpect(header().doesNotExist("Set-Cookie"));
        mvc.perform(post("/api/v1/auth/login").header("X-CodeItda-Request", "web")
            .with(request -> { request.setRemoteAddr("198.51.100.31"); return request; })
            .contentType("application/json").content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
            .andExpect(status().isOk());
    }
}
