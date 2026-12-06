package com.codeitda.auth.mail;

import java.time.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MailRequestLimiterTests {
    static class MutableClock extends Clock {
        Instant now=Instant.parse("2026-12-06T00:00:00Z");
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
        public Instant instant() { return now; }
    }
    @Test void accountCooldownAppliesAcrossIpsAndExpires() {
        var clock=new MutableClock(); var limiter=new MailRequestLimiter(clock);
        limiter.acquire("one","a@example.invalid","RESET_PASSWORD");
        assertThrows(MailRequestLimiter.Limited.class,()->limiter.acquire("two","a@example.invalid","RESET_PASSWORD"));
        clock.now=clock.now.plusSeconds(60);
        limiter.acquire("two","a@example.invalid","RESET_PASSWORD");
    }
    @Test void perAccountAndIpWindowsAreIndependentAndRecover() {
        var clock=new MutableClock(); var limiter=new MailRequestLimiter(clock);
        for(int i=0;i<5;i++) { limiter.acquire("ip"+i,"a@example.invalid","RESET_PASSWORD"); clock.now=clock.now.plusSeconds(60); }
        assertThrows(MailRequestLimiter.Limited.class,()->limiter.acquire("fresh","a@example.invalid","RESET_PASSWORD"));
        for(int i=0;i<20;i++) limiter.acquire("shared",i+"@example.invalid","RESET_PASSWORD");
        assertThrows(MailRequestLimiter.Limited.class,()->limiter.acquire("shared","fresh@example.invalid","RESET_PASSWORD"));
        clock.now=clock.now.plusSeconds(901); limiter.acquire("shared","a@example.invalid","RESET_PASSWORD");
    }
}
