package com.campusmate.user;

import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Deletes guest accounts older than 24 hours (all their data goes with them via ON DELETE CASCADE). */
@Component
public class DemoCleanup {

    private static final Logger log = LoggerFactory.getLogger(DemoCleanup.class);
    private final UserRepository users;

    public DemoCleanup(UserRepository users) {
        this.users = users;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 3_600_000)
    @Transactional
    public void deleteOldGuests() {
        int n = users.deleteDemoUsersCreatedBefore(Instant.now().minus(Duration.ofHours(24)));
        if (n > 0) {
            log.info("Deleted {} expired guest accounts", n);
        }
    }
}
