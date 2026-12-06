package com.codeitda.github.oauth;

import com.codeitda.global.ApiException;
import java.time.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GitHubOAuthFlowStoreTests {
    private static class TestClock extends Clock {
        Instant now=Instant.parse("2026-01-01T00:00:00Z");
        public Instant instant() { return now; }
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
    }
    @Test void browserBindingPkceAndOneTimeConsumption() {
        var store=new GitHubOAuthFlowStore();
        var started=store.start(1L,"session-id");
        assertEquals(43,started.state().length());
        assertThrows(ApiException.class,()->store.consume(started.state(),"wrong-browser"));
        var pending=store.consume(started.state(),started.browserToken());
        assertEquals("LINK",pending.mode());
        assertEquals(GitHubOAuthFlowStore.hash(pending.verifier()),started.challenge());
        assertNotEquals(started.challenge(),pending.verifier());
        assertThrows(ApiException.class,()->store.consume(started.state(),started.browserToken()));
    }
    @Test void expiresStateAndRegistrationAtFiveMinutes() {
        var clock=new TestClock();
        var store=new GitHubOAuthFlowStore(clock);
        var started=store.start(null,null);
        String ticket=store.registration(new GitHubOAuthProvider.Profile(1,"student"),"student@example.com",null);
        clock.now=clock.now.plusSeconds(300);
        assertThrows(ApiException.class,()->store.consume(started.state(),started.browserToken()));
        assertThrows(ApiException.class,()->store.peekRegistration(ticket));
    }
    @Test void registrationKeepsServerProofAndIsOneTime() {
        var store=new GitHubOAuthFlowStore();
        String ticket=store.registration(new GitHubOAuthProvider.Profile(3,"student"),"verified@example.com","previous-session");
        assertEquals("verified@example.com",store.peekRegistration(ticket).email());
        assertEquals(3,store.consumeRegistration(ticket).profile().id());
        assertThrows(ApiException.class,()->store.consumeRegistration(ticket));
        assertThrows(ApiException.class,()->store.peekRegistration(null));
    }
    @Test void boundedPendingRequestsRecoverAfterExpiration() {
        var clock=new TestClock();
        var store=new GitHubOAuthFlowStore(clock);
        for(int i=0;i<1000;i++) store.start(null,null);
        assertEquals("GITHUB_OAUTH_BUSY",assertThrows(ApiException.class,()->store.start(null,null)).code);
        clock.now=clock.now.plusSeconds(300);
        assertNotNull(store.start(null,null));
    }
}
