package com.codeitda.auth;

import com.codeitda.global.ApiException;
import java.time.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import static org.junit.jupiter.api.Assertions.*;

class LoginAttemptLimiterTests {
    static class TestClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(Duration duration) { now = now.plus(duration); }
    }
    private void fail(LoginAttemptLimiter limiter, String email, String ip) {
        ApiException error = assertThrows(ApiException.class, () -> limiter.authenticate(email, ip, () -> {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "invalid");
        }));
        assertEquals("INVALID_CREDENTIALS", error.code);
    }

    @Test void normalizedEmailSharesLimitAndWindowExpires() {
        var clock = new TestClock();
        var limiter = new LoginAttemptLimiter(2, 50, 60, 20, clock);
        fail(limiter, "Student@Example.com", "ip1");
        fail(limiter, " student@example.com ", "ip1");
        var blocked = assertThrows(LoginThrottledException.class,
            () -> limiter.authenticate("STUDENT@example.com", "ip1", () -> "not called"));
        assertEquals(60, blocked.retryAfterSeconds);
        clock.advance(Duration.ofMillis(59500));
        assertEquals(1, assertThrows(LoginThrottledException.class,
            () -> limiter.authenticate("student@example.com", "ip1", () -> "no")).retryAfterSeconds);
        clock.advance(Duration.ofMillis(500));
        assertEquals("ok", limiter.authenticate("student@example.com", "ip1", () -> "ok"));
    }

    @Test void successResetsAccountFailuresButCannotResetAddressFailures() {
        var limiter = new LoginAttemptLimiter(2, 3, 60, 20, new TestClock());
        fail(limiter, "a@example.com", "ip1");
        limiter.authenticate("a@example.com", "ip1", () -> "ok");
        fail(limiter, "a@example.com", "ip1");
        limiter.authenticate("a@example.com", "ip1", () -> "ok");
        fail(limiter, "b@example.com", "ip1");
        assertThrows(LoginThrottledException.class, () -> limiter.authenticate("c@example.com", "ip1", () -> "no"));
        assertEquals("ok", limiter.authenticate("a@example.com", "ip2", () -> "ok"));
    }

    @Test void concurrentAttemptsReserveBudgetBeforePasswordCheckAndReleaseOnCompletion() throws Exception {
        var limiter = new LoginAttemptLimiter(1, 50, 60, 20, new TestClock());
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var executor = Executors.newSingleThreadExecutor();
        try {
            var first = executor.submit(() -> limiter.authenticate("a@example.com", "ip1", () -> {
                entered.countDown();
                try { assertTrue(release.await(5, TimeUnit.SECONDS)); }
                catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IllegalStateException(ex); }
                return "ok";
            }));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            assertEquals(1, assertThrows(LoginThrottledException.class,
                () -> limiter.authenticate("a@example.com", "ip1", () -> "no")).retryAfterSeconds);
            release.countDown();
            assertEquals("ok", first.get(5, TimeUnit.SECONDS));
            assertEquals("next", limiter.authenticate("a@example.com", "ip1", () -> "next"));
        } finally { release.countDown(); executor.shutdownNow(); }
    }

    @Test void infrastructureFailureDoesNotConsumeFailedPasswordBudget() {
        var limiter = new LoginAttemptLimiter(1, 50, 60, 20, new TestClock());
        assertThrows(IllegalStateException.class, () -> limiter.authenticate("a@example.com", "ip1", () -> {
            throw new IllegalStateException("database unavailable");
        }));
        assertEquals("ok", limiter.authenticate("a@example.com", "ip1", () -> "ok"));
    }

    @Test void boundedStorageDoesNotEvictActiveLimitsAndReclaimsExpiredEntries() {
        var clock = new TestClock();
        var limiter = new LoginAttemptLimiter(5, 50, 60, 2, clock);
        limiter.authenticate("a@example.com", "ip1", () -> "ok");
        assertThrows(LoginThrottledException.class, () -> limiter.authenticate("b@example.com", "ip2", () -> "no"));
        assertEquals("ok", limiter.authenticate("a@example.com", "ip1", () -> "ok"));
        clock.advance(Duration.ofSeconds(60));
        assertEquals("ok", limiter.authenticate("b@example.com", "ip2", () -> "ok"));
    }
}
