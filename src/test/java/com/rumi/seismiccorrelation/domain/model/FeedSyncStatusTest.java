package com.rumi.seismiccorrelation.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class FeedSyncStatusTest {

    static final Instant NOW = Instant.parse("2026-11-28T18:00:00Z");
    static final Duration STALE_AFTER = Duration.ofMinutes(3);

    @Test
    void aFeedNeverReadIsStale() {
        assertThat(FeedSyncStatus.never("IGP-CENSIS").isStale(NOW, STALE_AFTER)).isTrue();
    }

    @Test
    void aFeedReadWithinTheLimitIsNotStale() {
        FeedSyncStatus status = FeedSyncStatus.never("IGP-CENSIS").succeeded(NOW.minus(STALE_AFTER));

        assertThat(status.isStale(NOW, STALE_AFTER)).isFalse();
        assertThat(status.isStale(NOW.plusSeconds(1), STALE_AFTER)).isTrue();
    }

    @Test
    void failuresKeepTheLastSuccessAndAreCountedUntilTheNextSuccess() {
        FeedSyncStatus failedTwice = FeedSyncStatus.never("IGP-CENSIS")
                .succeeded(NOW.minusSeconds(180))
                .failed(NOW.minusSeconds(120), "first")
                .failed(NOW.minusSeconds(60), "second");

        assertThat(failedTwice).isEqualTo(new FeedSyncStatus(
                "IGP-CENSIS", NOW.minusSeconds(60), NOW.minusSeconds(180), 2, "second"));
        assertThat(failedTwice.succeeded(NOW)).isEqualTo(new FeedSyncStatus("IGP-CENSIS", NOW, NOW, 0, null));
    }
}
