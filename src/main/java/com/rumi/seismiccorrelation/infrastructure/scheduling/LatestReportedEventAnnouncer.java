package com.rumi.seismiccorrelation.infrastructure.scheduling;

import com.rumi.seismiccorrelation.application.ReportedEventsSyncService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * At startup, announces the latest stored earthquake once, so that a Notification that missed it (it started later,
 * or the broker was down) has it without waiting for the next report of the IGP. Off with the polling (tests).
 */
@Component
@ConditionalOnProperty(name = "rumi.igp.polling.enabled", havingValue = "true", matchIfMissing = true)
public class LatestReportedEventAnnouncer implements ApplicationRunner {

    private final ReportedEventsSyncService syncService;

    public LatestReportedEventAnnouncer(ReportedEventsSyncService syncService) {
        this.syncService = syncService;
    }

    @Override
    public void run(ApplicationArguments args) {
        syncService.announceLatest();
    }
}
