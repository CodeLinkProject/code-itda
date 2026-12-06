package com.codeitda.auth;

import com.codeitda.global.ApiException;
import com.codeitda.member.MemberService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class LoginAttemptLimiter {
    private record Key(String address, String email) {}
    private static class Bucket {
        Instant until;
        int failures;
        int inFlight;
        Bucket(Instant until) { this.until = until; }
    }
    private record Attempt(Bucket account, Bucket address) {}
    private final Map<Key, Bucket> buckets = new HashMap<>();
    private final int accountLimit;
    private final int addressLimit;
    private final int maxKeys;
    private final Duration window;
    private final Clock clock;
    private Instant nextSweep = Instant.MIN;

    @Autowired
    public LoginAttemptLimiter(@Value("${auth.login-limit.account-failures:5}") int accountLimit,
        @Value("${auth.login-limit.ip-failures:50}") int addressLimit,
        @Value("${auth.login-limit.window-seconds:900}") long seconds,
        @Value("${auth.login-limit.max-keys:20000}") int maxKeys) {
        this(accountLimit, addressLimit, seconds, maxKeys, Clock.systemUTC());
    }
    LoginAttemptLimiter(int accountLimit, int addressLimit, long seconds, int maxKeys, Clock clock) {
        if (accountLimit < 1 || addressLimit < 1 || seconds < 1 || maxKeys < 2) {
            throw new IllegalArgumentException("Login limit settings must be positive; max-keys must be at least 2");
        }
        this.accountLimit = accountLimit;
        this.addressLimit = addressLimit;
        this.window = Duration.ofSeconds(seconds);
        this.maxKeys = maxKeys;
        this.clock = clock;
    }

    public <T> T authenticate(String email, String remoteAddress, Supplier<T> authenticate) {
        Attempt attempt = reserve(MemberService.normalizeEmail(email), remoteAddress);
        boolean success = false;
        boolean invalidPassword = false;
        try {
            T result = authenticate.get();
            success = true;
            return result;
        } catch (ApiException ex) {
            invalidPassword = "INVALID_CREDENTIALS".equals(ex.code);
            throw ex;
        } finally {
            finish(attempt, success, invalidPassword);
        }
    }

    private synchronized Attempt reserve(String email, String address) {
        Instant now = clock.instant();
        if (!now.isBefore(nextSweep) || buckets.size() >= maxKeys) {
            buckets.values().removeIf(b -> !now.isBefore(b.until) && b.inFlight == 0);
            nextSweep = now.plusSeconds(60);
        }
        Key accountKey = new Key(address, email);
        Key addressKey = new Key(address, null);
        int needed = (buckets.containsKey(accountKey) ? 0 : 1) + (buckets.containsKey(addressKey) ? 0 : 1);
        if (buckets.size() + needed > maxKeys) throw new LoginThrottledException(60);
        Bucket account = buckets.computeIfAbsent(accountKey, key -> new Bucket(now.plus(window)));
        Bucket ip = buckets.computeIfAbsent(addressKey, key -> new Bucket(now.plus(window)));
        resetExpired(account, now);
        resetExpired(ip, now);
        long wait = 0;
        if (account.failures + account.inFlight >= accountLimit) {
            wait = account.failures >= accountLimit ? retryAfter(account, now) : 1;
        }
        if (ip.failures + ip.inFlight >= addressLimit) {
            wait = Math.max(wait, ip.failures >= addressLimit ? retryAfter(ip, now) : 1);
        }
        if (wait > 0) throw new LoginThrottledException(wait);
        account.inFlight++;
        ip.inFlight++;
        return new Attempt(account, ip);
    }
    private long retryAfter(Bucket bucket, Instant now) {
        return Math.max(1, (Duration.between(now, bucket.until).toMillis() + 999) / 1000);
    }
    private void resetExpired(Bucket bucket, Instant now) {
        if (!now.isBefore(bucket.until)) {
            bucket.failures = 0;
            bucket.until = now.plus(window);
        }
    }
    private synchronized void finish(Attempt attempt, boolean success, boolean invalidPassword) {
        Instant now = clock.instant();
        resetExpired(attempt.account(), now);
        resetExpired(attempt.address(), now);
        attempt.account().inFlight--;
        attempt.address().inFlight--;
        if (success) attempt.account().failures = 0;
        if (invalidPassword) {
            attempt.account().failures++;
            attempt.address().failures++;
        }
    }
}
