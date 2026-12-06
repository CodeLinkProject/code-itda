package com.codeitda.auth;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "auth.session-cleanup.enabled", havingValue = "true", matchIfMissing = true)
public class AuthMaintenanceSchedule {
    private final SessionCleanupService cleanup;
    private final com.codeitda.auth.mail.MailTokenCleanup mailCleanup;
    public AuthMaintenanceSchedule(SessionCleanupService cleanup,com.codeitda.auth.mail.MailTokenCleanup mailCleanup) {
        this.cleanup = cleanup; this.mailCleanup=mailCleanup;
    }

    @Scheduled(fixedDelayString = "${auth.session-cleanup.interval-ms:3600000}",
        initialDelayString = "${auth.session-cleanup.initial-delay-ms:60000}")
    public void cleanExpiredSessions() { cleanup.purgeExpired(); mailCleanup.purgeExpired(); }
}
