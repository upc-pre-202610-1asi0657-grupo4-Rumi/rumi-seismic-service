package com.rumi.seismiccorrelation.infrastructure.scheduling;

import com.rumi.seismiccorrelation.application.ReportedEventsSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Reads the IGP every rumi.igp.poll-interval (60 s) so the dashboards never call it. The next run is the
 * retry of a failed one; the circuit breaker spares the IGP while it is down. Turned off with
 * rumi.igp.polling.enabled=false (the tests run the sync themselves).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "rumi.igp.polling.enabled", havingValue = "true", matchIfMissing = true)
public class IgpSyncScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(IgpSyncScheduler.class);

    private final ReportedEventsSyncService syncService;

    public IgpSyncScheduler(ReportedEventsSyncService syncService) {
        this.syncService = syncService;
    }

    @Scheduled(initialDelayString = "${rumi.igp.initial-delay:5s}", fixedDelayString = "${rumi.igp.poll-interval:60s}")
    public void syncReportedEvents() {
        try {
            syncService.sync();
        } catch (RuntimeException failure) {
            LOGGER.error("IGP sync could not store the reported events: {}", failure.getClass().getSimpleName(),
                    failure);
        }
    }
}
