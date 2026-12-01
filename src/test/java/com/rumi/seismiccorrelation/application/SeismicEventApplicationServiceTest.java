package com.rumi.seismiccorrelation.application;

import com.rumi.seismiccorrelation.domain.model.FeedSyncStatus;
import com.rumi.seismiccorrelation.domain.model.IgpReport;
import com.rumi.seismiccorrelation.domain.model.SeismicEvent;
import com.rumi.seismiccorrelation.domain.service.ReportedEventsSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SeismicEventApplicationServiceTest {

    static final Instant NOW = Instant.parse("2026-11-28T18:00:00Z");

    private InMemorySeismicEventRepository events;
    private InMemoryFeedSyncStatusRepository statuses;
    private ReportedEventsSource source;
    private SeismicEventApplicationService service;

    @BeforeEach
    void setUp() {
        events = new InMemorySeismicEventRepository();
        statuses = new InMemoryFeedSyncStatusRepository();
        source = mock(ReportedEventsSource.class);
        when(source.feed()).thenReturn("IGP-CENSIS");
        service = new SeismicEventApplicationService(events, statuses, source, Clock.fixed(NOW, ZoneOffset.UTC),
                Duration.ofMinutes(3));
    }

    @Test
    void theLatestEventComesFromTheDatabaseWithoutCallingTheIgp() {
        store("2026-1", "2026-11-27T10:00:00Z");
        SeismicEvent latest = store("2026-2", "2026-11-28T10:00:00Z");

        assertThat(service.getLatestEvent().getId()).isEqualTo(latest.getId());
        verifyNoSourceReads();
    }

    @Test
    void failsWhenNothingIsStoredYet() {
        assertThatThrownBy(() -> service.getLatestEvent())
                .isInstanceOf(SeismicFeedUnavailableException.class)
                .hasMessage("No seismic event reported by the IGP is stored yet");
    }

    @Test
    void recentEventsAreTheLatestStoredOnesNewestFirstWithTheLastSync() {
        store("2026-1", "2026-11-26T10:00:00Z");
        store("2026-3", "2026-11-28T10:00:00Z");
        store("2026-2", "2026-11-27T10:00:00Z");
        statuses.save(FeedSyncStatus.never("IGP-CENSIS").succeeded(NOW.minusSeconds(60)));

        SeismicEventApplicationService.RecentSeismicEvents recent = service.recentEvents(2);

        assertThat(recent.feed()).isEqualTo("IGP-CENSIS");
        assertThat(recent.lastSyncAt()).isEqualTo(NOW.minusSeconds(60));
        assertThat(recent.stale()).isFalse();
        assertThat(recent.events()).extracting(event -> event.getIgpCode().orElseThrow())
                .containsExactly("2026-3", "2026-2");
        verifyNoSourceReads();
    }

    @Test
    void recentEventsAreStaleWhenTheIgpWasNotReadForAWhile() {
        store("2026-1", "2026-11-26T10:00:00Z");
        statuses.save(FeedSyncStatus.never("IGP-CENSIS").succeeded(NOW.minus(Duration.ofMinutes(10)))
                .failed(NOW, "Circuit open: the IGP is not called for now"));

        SeismicEventApplicationService.RecentSeismicEvents recent = service.recentEvents(20);

        assertThat(recent.stale()).isTrue();
        assertThat(recent.lastSyncAt()).isEqualTo(NOW.minus(Duration.ofMinutes(10)));
        assertThat(recent.events()).hasSize(1);
    }

    @Test
    void recentEventsBeforeAnySyncAreEmptyAndStale() {
        SeismicEventApplicationService.RecentSeismicEvents recent = service.recentEvents(20);

        assertThat(recent.events()).isEmpty();
        assertThat(recent.lastSyncAt()).isNull();
        assertThat(recent.stale()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 51})
    void rejectsALimitOutOfRange(int limit) {
        assertThatThrownBy(() -> service.recentEvents(limit))
                .isInstanceOf(InvalidQueryException.class)
                .hasMessage("limit must be between 1 and 50");
    }

    @Test
    void listsTheStoredEventsInTheRange() {
        store("2026-1", "2026-09-30T10:00:00Z");
        SeismicEvent inside = store("2026-2", "2026-10-03T10:00:00Z");

        assertThat(service.listEvents(Instant.parse("2026-10-01T00:00:00Z"), Instant.parse("2026-10-07T00:00:00Z")))
                .extracting(SeismicEvent::getId).containsExactly(inside.getId());
    }

    @Test
    void listsEveryStoredEventWithoutBounds() {
        store("2026-1", "2026-09-30T10:00:00Z");
        store("2026-2", "2026-10-03T10:00:00Z");

        assertThat(service.listEvents(null, null)).hasSize(2);
    }

    @Test
    void rejectsAReversedRange() {
        assertThatThrownBy(() -> service.listEvents(
                Instant.parse("2026-10-07T00:00:00Z"), Instant.parse("2026-10-01T00:00:00Z")))
                .isInstanceOf(InvalidQueryException.class)
                .hasMessage("from must not be after to");
    }

    private SeismicEvent store(String code, String occurredAt) {
        return events.save(new SeismicEvent(code, 4.0, "M", Instant.parse(occurredAt), -12.0, -77.0, 30.0, "Lima",
                IgpReport.ofCode(code)));
    }

    private void verifyNoSourceReads() {
        verify(source, never()).fetchLatest();
    }
}
