package com.codeitda.auth.mail;

import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MailTokenCleanup {
    private final AccountMailTokenRepository tokens;
    public MailTokenCleanup(AccountMailTokenRepository tokens) { this.tokens=tokens; }
    @Transactional
    public int purgeExpired() {
        var expired=tokens.findTop500ByExpiresAtBeforeOrderByExpiresAtAsc(Instant.now());
        if(!expired.isEmpty()) tokens.deleteAllInBatch(expired);
        return expired.size();
    }
}
