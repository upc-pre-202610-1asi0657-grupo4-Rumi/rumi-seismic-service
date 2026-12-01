package com.rumi.seismiccorrelation.application;

import com.rumi.seismiccorrelation.domain.model.FeedSyncStatus;
import com.rumi.seismiccorrelation.domain.model.SeismicEvent;
import com.rumi.seismiccorrelation.domain.repository.FeedSyncStatusRepository;
import com.rumi.seismiccorrelation.domain.repository.SeismicEventRepository;
import com.rumi.seismiccorrelation.domain.service.ReportedEventsSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Seismic events for the API (US13). Every read comes from the database: the IGP is only read by
 * ReportedEventsSyncService, so the dashboards keep working while it is down (QA-05).
 */
@Service
public class SeismicEventApplicationService {

    public static final int MAX_RECENT_LIMIT = 50;

    private final SeismicEventRepository seismicEventRepository;
    private final FeedSyncStatusRepository syncStatusRepository;
    private final String feed;
    private final Clock clock;
    private final Duration staleAfter;

    public SeismicEventApplicationService(
            SeismicEventRepository seismicEventRepository,
            FeedSyncStatusRepository syncStatusRepository,
            ReportedEventsSource source,
            Clock clock,
            @Value("${rumi.igp.stale-after:3m}") Duration staleAfter
    ) {
        this.seismicEventRepository = seismicEventRepository;
        this.syncStatusRepository = syncStatusRepository;
        this.feed = source.feed();
        this.clock = clock;
        this.staleAfter = staleAfter;
    }

    /** The stored event that occurred last; fails when nothing has been stored yet. */
    public SeismicEvent getLatestEvent() {
        return seismicEventRepository.findLatest().orElseThrow(SeismicFeedUnavailableException::new);
    }

    /**
     * The limit stored events that occurred last, with the time of the last successful synchronization with
     * the IGP. stale is true when the IGP was never read or not read within rumi.igp.stale-after.
     */
    public RecentSeismicEvents recentEvents(int limit) {
        if (limit < 1 || limit > MAX_RECENT_LIMIT) {
            throw new InvalidQueryException("limit must be between 1 and " + MAX_RECENT_LIMIT);
        }
        FeedSyncStatus status = syncStatusRepository.find(feed).orElse(FeedSyncStatus.never(feed));
        return new RecentSeismicEvents(
                feed,
                status.lastSuccessAt(),
                status.isStale(clock.instant(), staleAfter),
                seismicEventRepository.findRecent(limit)
        );
    }

    /** US13: stored events, newest first, optionally between from and to (both inclusive). */
    public List<SeismicEvent> listEvents(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidQueryException("from must not be after to");
        }
        return seismicEventRepository.findOccurredBetween(from, to);
    }

    public record RecentSeismicEvents(String feed, Instant lastSyncAt, boolean stale, List<SeismicEvent> events) {
    }
}
