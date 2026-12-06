package com.codeitda.global;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class ProductionConfigurationTests {
    MockEnvironment valid() { return new MockEnvironment().withProperty("auth.cookie-secure","true").withProperty("github.oauth.frontend-origin","https://learn.example.invalid"); }
    @Test void acceptsHttpsWithExternalIntegrationsDisabled() { assertDoesNotThrow(()->new ProductionConfiguration(valid()).validate()); }
    @Test void rejectsHttpAndInsecureCookies() {
        assertThrows(IllegalStateException.class,()->new ProductionConfiguration(valid().withProperty("github.oauth.frontend-origin","http://learn.example.invalid")).validate());
        assertThrows(IllegalStateException.class,()->new ProductionConfiguration(valid().withProperty("auth.cookie-secure","false")).validate());
    }
    @Test void rejectsLocalInboxAndTestJwtKey() {
        assertThrows(IllegalStateException.class,()->new ProductionConfiguration(valid().withProperty("auth.mail.mode","local")).validate());
        assertThrows(IllegalStateException.class,()->new ProductionConfiguration(valid().withProperty("JWT_SECRET","MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")).validate());
    }
    @Test void rejectsPartialOAuthAndMismatchedCallback() {
        assertThrows(IllegalStateException.class,()->new ProductionConfiguration(valid().withProperty("github.oauth.client-id","test-client")).validate());
        var env=valid().withProperty("github.oauth.client-id","test-client").withProperty("github.oauth.client-secret","test-secret")
            .withProperty("github.oauth.callback","https://another.example.invalid/api/v1/auth/github/callback");
        assertThrows(IllegalStateException.class,()->new ProductionConfiguration(env).validate());
    }
    @Test void acceptsMatchingOAuthAndRejectsSmtpWithoutRequiredTls() {
        var env=valid().withProperty("github.oauth.client-id","test-client").withProperty("github.oauth.client-secret","test-secret")
            .withProperty("github.oauth.callback","https://learn.example.invalid/api/v1/auth/github/callback");
        assertDoesNotThrow(()->new ProductionConfiguration(env).validate());
        env.withProperty("auth.mail.mode","smtp").withProperty("spring.mail.host","smtp.example.invalid").withProperty("auth.mail.from","mail@example.invalid")
            .withProperty("spring.mail.properties.mail.smtp.starttls.required","false");
        assertThrows(IllegalStateException.class,()->new ProductionConfiguration(env).validate());
    }
}
