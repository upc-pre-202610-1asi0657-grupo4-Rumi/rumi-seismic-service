package com.rumi.seismiccorrelation.application;

import com.rumi.seismiccorrelation.domain.event.SeismicEventReported;
import com.rumi.seismiccorrelation.domain.event.SeismicEventReportedPublisher;
import com.rumi.seismiccorrelation.domain.model.FeedSyncStatus;
import com.rumi.seismiccorrelation.domain.model.SeismicEvent;
import com.rumi.seismiccorrelation.domain.repository.FeedSyncStatusRepository;
import com.rumi.seismiccorrelation.domain.repository.SeismicEventRepository;
import com.rumi.seismiccorrelation.domain.service.ReportedEventsSource;
import com.rumi.seismiccorrelation.domain.service.ReportedEventsUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Stores the events recently reported by the IGP (US13), idempotently by IGP code:
 * <ul>
 *   <li>a new code is stored and, when it can matter, correlated with the buildings (processOfficialEvent);</li>
 *   <li>a stored code is neither duplicated nor correlated again; a revised report (magnitude, reference…)
 *       updates the stored event;</li>
 *   <li>an event stored before the IGP code was kept (same time, magnitude and epicenter) gets the code.</li>
 * </ul>
 * An event is correlated only if its magnitude reaches rumi.correlation.min-magnitude and it occurred within
 * rumi.correlation.retention (older events have no readings left in memory). Each run records its result in
 * the sync status of the feed. Every new or revised event is announced (SeismicEventReported, T10b) after it is
 * stored; a failed announcement never stops the sync.
 */
@Service
public class ReportedEventsSyncService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReportedEventsSyncService.class);

    private final ReportedEventsSource source;
    private final SeismicEventRepository seismicEventRepository;
    private final FeedSyncStatusRepository syncStatusRepository;
    private final SeismicCorrelationApplicationService correlationApplicationService;
    private final SeismicEventReportedPublisher reportedEvents;
    private final Clock clock;
    private final double minMagnitude;
    private final Duration retention;

    public ReportedEventsSyncService(
            ReportedEventsSource source,
            SeismicEventRepository seismicEventRepository,
            FeedSyncStatusRepository syncStatusRepository,
            SeismicCorrelationApplicationService correlationApplicationService,
            SeismicEventReportedPublisher reportedEvents,
            Clock clock,
            @Value("${rumi.correlation.min-magnitude:4.5}") double minMagnitude,
            @Value("${rumi.correlation.retention:30m}") Duration retention
    ) {
        this.source = source;
        this.seismicEventRepository = seismicEventRepository;
        this.syncStatusRepository = syncStatusRepository;
        this.correlationApplicationService = correlationApplicationService;
        this.reportedEvents = reportedEvents;
        this.clock = clock;
        this.minMagnitude = minMagnitude;
        this.retention = retention;
    }

    public SyncResult sync() {
        Instant now = Timestamps.now(clock);
        FeedSyncStatus status = syncStatusRepository.find(source.feed()).orElse(FeedSyncStatus.never(source.feed()));
        List<SeismicEvent> reported;
        try {
            reported = source.fetchLatest();
        } catch (ReportedEventsUnavailableException unavailable) {
            FeedSyncStatus failed = syncStatusRepository.save(status.failed(now, unavailable.getMessage()));
            LOGGER.warn("IGP sync failed ({} in a row): {}", failed.consecutiveFailures(), unavailable.getMessage());
            return SyncResult.unavailable();
        }
        SyncResult result = SyncResult.empty(reported.size());
        for (SeismicEvent event : reported.stream().sorted(Comparator.comparing(SeismicEvent::getOccurredAt)).toList()) {
            result = result.add(store(event, now));
        }
        syncStatusRepository.save(status.succeeded(now));
        if (result.stored() > 0 || result.revised() > 0) {
            LOGGER.info("IGP sync: {} reported, {} new, {} revised, {} correlated",
                    result.received(), result.stored(), result.revised(), result.correlated());
        }
        return result;
    }

    private Outcome store(SeismicEvent reported, Instant now) {
        String code = reported.getIgpCode().orElseThrow(() -> new IllegalArgumentException(
                "A reported event must carry its IGP code"));
        Optional<SeismicEvent> stored = seismicEventRepository.findByIgpCode(code)
                .or(() -> seismicEventRepository.findSameOccurrence(reported));
        if (stored.isPresent()) {
            return revise(stored.get(), reported);
        }
        SeismicEvent saved;
        try {
            saved = seismicEventRepository.save(reported);
        } catch (DataIntegrityViolationException storedConcurrently) {
            return Outcome.UNCHANGED;
        }
        announce(saved, now);
        if (!worthCorrelating(saved, now)) {
            return Outcome.STORED;
        }
        correlationApplicationService.processOfficialEvent(saved);
        return Outcome.CORRELATED;
    }

    private Outcome revise(SeismicEvent stored, SeismicEvent reported) {
        if (!stored.isRevisedBy(reported)) {
            return Outcome.UNCHANGED;
        }
        announce(seismicEventRepository.save(stored.revisedWith(reported)), Timestamps.now(clock));
        return Outcome.REVISED;
    }

    /**
     * Announces the latest stored earthquake again (at startup), for a consumer that missed it. Nothing when no
     * event with an IGP code is stored.
     */
    public void announceLatest() {
        seismicEventRepository.findLatest()
                .filter(event -> event.getIgpCode().isPresent())
                .ifPresent(event -> announce(event, Timestamps.now(clock)));
    }

    private void announce(SeismicEvent event, Instant now) {
        if (event.getIgpCode().isPresent()) {
            reportedEvents.publish(SeismicEventReported.of(event, now));
        }
    }

    private boolean worthCorrelating(SeismicEvent event, Instant now) {
        return event.getMagnitude() >= minMagnitude && !event.getOccurredAt().isBefore(now.minus(retention));
    }

    enum Outcome { UNCHANGED, STORED, CORRELATED, REVISED }

    /**
     * @param received   usable events read from the source
     * @param stored     new events stored (correlated or not)
     * @param correlated new events passed to the correlation
     * @param revised    stored events updated by a newer report
     */
    public record SyncResult(boolean available, int received, int stored, int correlated, int revised) {

        static SyncResult unavailable() {
            return new SyncResult(false, 0, 0, 0, 0);
        }

        static SyncResult empty(int received) {
            return new SyncResult(true, received, 0, 0, 0);
        }

        SyncResult add(Outcome outcome) {
            return switch (outcome) {
                case UNCHANGED -> this;
                case STORED -> new SyncResult(available, received, stored + 1, correlated, revised);
                case CORRELATED -> new SyncResult(available, received, stored + 1, correlated + 1, revised);
                case REVISED -> new SyncResult(available, received, stored, correlated, revised + 1);
            };
        }
    }
}
