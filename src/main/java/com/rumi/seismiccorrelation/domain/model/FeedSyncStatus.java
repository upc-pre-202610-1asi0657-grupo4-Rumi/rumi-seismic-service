package com.rumi.seismiccorrelation.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * How the last synchronizations with an external seismic feed went. lastSuccessAt is the time of the last
 * synchronization that read the feed, so the dashboards can show how recent the stored events are.
 */
public record FeedSyncStatus(
        String feed,
        Instant lastAttemptAt,
        Instant lastSuccessAt,
        int consecutiveFailures,
        String lastError
) {

    public FeedSyncStatus {
        Objects.requireNonNull(feed, "Feed is required");
    }

    public static FeedSyncStatus never(String feed) {
        return new FeedSyncStatus(feed, null, null, 0, null);
    }

    public FeedSyncStatus succeeded(Instant at) {
        return new FeedSyncStatus(feed, at, at, 0, null);
    }

    public FeedSyncStatus failed(Instant at, String error) {
        return new FeedSyncStatus(feed, at, lastSuccessAt, consecutiveFailures + 1, error);
    }

    /** True when the feed was never read or was last read more than staleAfter before now. */
    public boolean isStale(Instant now, Duration staleAfter) {
        return lastSuccessAt == null || lastSuccessAt.plus(staleAfter).isBefore(now);
    }
}
