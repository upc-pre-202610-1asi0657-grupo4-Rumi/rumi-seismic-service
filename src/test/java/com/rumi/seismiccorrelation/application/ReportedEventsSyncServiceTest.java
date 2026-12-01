package com.rumi.seismiccorrelation.application;

import com.rumi.seismiccorrelation.domain.event.SeismicEventReported;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rumi.seismiccorrelation.domain.model.FeedSyncStatus;
import com.rumi.seismiccorrelation.domain.model.IgpReport;
import com.rumi.seismiccorrelation.domain.model.SeismicEvent;
import com.rumi.seismiccorrelation.domain.service.ReportedEventsSource;
import com.rumi.seismiccorrelation.domain.service.ReportedEventsUnavailableException;
import com.rumi.seismiccorrelation.infrastructure.external.igp.FixtureArcGisQueryOperation;
import com.rumi.seismiccorrelation.infrastructure.external.igp.IgpReportedEventMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class ReportedEventsSyncServiceTest {

    /** 14 minutes after 2026-838 (M4.5, 17:45:44Z), the latest event of the real fixture. */
    static final Instant NOW = Instant.parse("2026-11-28T18:00:00Z");
    static final Duration RETENTION = Duration.ofMinutes(30);

    private InMemorySeismicEventRepository events;
    private InMemoryFeedSyncStatusRepository statuses;
    private SeismicCorrelationApplicationService correlation;
    private Supplier<List<SeismicEvent>> answer;
    private List<SeismicEventReported> announced;
    private ReportedEventsSyncService service;

    @BeforeEach
    void setUp() {
        events = new InMemorySeismicEventRepository();
        statuses = new InMemoryFeedSyncStatusRepository();
        correlation = mock(SeismicCorrelationApplicationService.class);
        announced = new ArrayList<>();
        answer = ReportedEventsSyncServiceTest::realFixture;
        service = service(4.5);
    }

    @Test
    void storesTheReportedEventsAndCorrelatesOnlyTheRecentStrongOnes() {
        ReportedEventsSyncService.SyncResult result = service.sync();

        assertThat(result).isEqualTo(new ReportedEventsSyncService.SyncResult(true, 20, 20, 1, 0));
        assertThat(events.size()).isEqualTo(20);
        ArgumentCaptor<SeismicEvent> correlated = ArgumentCaptor.forClass(SeismicEvent.class);
        verify(correlation).processOfficialEvent(correlated.capture());
        assertThat(correlated.getValue().getIgpCode()).contains("2026-838");
        assertThat(correlated.getValue().getId()).matches("[0-9a-f-]{36}");
    }

    @Test
    void aSecondSyncNeitherDuplicatesNorCorrelatesAgain() {
        service.sync();

        ReportedEventsSyncService.SyncResult second = service.sync();

        assertThat(second).isEqualTo(new ReportedEventsSyncService.SyncResult(true, 20, 0, 0, 0));
        assertThat(events.size()).isEqualTo(20);
        verify(correlation, times(1)).processOfficialEvent(any());
    }

    @Test
    void aRevisedReportUpdatesTheStoredEventWithoutCorrelatingAgain() {
        answer = () -> List.of(reported("2026-900", 4.6, NOW.minusSeconds(120)));
        service.sync();
        SeismicEvent first = events.findByIgpCode("2026-900").orElseThrow();

        answer = () -> List.of(reported("2026-900", 4.8, NOW.minusSeconds(120)));
        ReportedEventsSyncService.SyncResult result = service.sync();

        assertThat(result.revised()).isEqualTo(1);
        SeismicEvent revised = events.findByIgpCode("2026-900").orElseThrow();
        assertThat(revised.getId()).isEqualTo(first.getId());
        assertThat(revised.getMagnitude()).isEqualTo(4.8);
        assertThat(events.size()).isEqualTo(1);
        verify(correlation, times(1)).processOfficialEvent(any());
    }

    @Test
    void aRecentEventBelowTheMinimumMagnitudeIsStoredButNotCorrelated() {
        answer = () -> List.of(reported("2026-901", 4.4, NOW.minusSeconds(60)));

        assertThat(service.sync().stored()).isEqualTo(1);
        verify(correlation, never()).processOfficialEvent(any());
    }

    @Test
    void theMinimumMagnitudeCanBeLoweredForADemo() {
        service = service(3.0);
        answer = () -> List.of(reported("2026-902", 3.4, NOW.minusSeconds(60)));

        assertThat(service.sync().correlated()).isEqualTo(1);
    }

    @Test
    void anEventOlderThanTheRetentionIsStoredButNotCorrelated() {
        answer = () -> List.of(reported("2026-903", 6.0, NOW.minus(RETENTION).minusSeconds(1)));

        assertThat(service.sync().stored()).isEqualTo(1);
        verify(correlation, never()).processOfficialEvent(any());
    }

    @Test
    void anEventStoredBeforeTheCodeWasKeptGetsTheCode() {
        SeismicEvent legacy = events.save(new SeismicEvent("legacy", 4.6, "Mw", NOW.minusSeconds(120), -12.05,
                -77.12, Double.NaN, "Callao, 35 km SW"));
        answer = () -> List.of(reported("2026-904", 4.6, NOW.minusSeconds(120)));

        ReportedEventsSyncService.SyncResult result = service.sync();

        assertThat(result.revised()).isEqualTo(1);
        assertThat(events.size()).isEqualTo(1);
        assertThat(events.findByIgpCode("2026-904")).hasValueSatisfying(
                event -> assertThat(event.getId()).isEqualTo(legacy.getId()));
        verify(correlation, never()).processOfficialEvent(any());
    }

    @Test
    void anEventStoredConcurrentlyIsNotCorrelatedTwice() {
        InMemorySeismicEventRepository racing = new InMemorySeismicEventRepository() {
            @Override
            public SeismicEvent save(SeismicEvent event) {
                throw new DataIntegrityViolationException("uk_seismic_events_igp_code");
            }
        };
        service = new ReportedEventsSyncService(source(), racing, statuses, correlation, announced::add,
                Clock.fixed(NOW, ZoneOffset.UTC), 4.5, RETENTION);

        assertThat(service.sync().stored()).isZero();
        verify(correlation, never()).processOfficialEvent(any());
    }

    @Test
    void everyNewEventIsAnnouncedOnceAndAnUnchangedOneIsNot() {
        service.sync();
        service.sync();

        assertThat(announced).hasSize(20);
        assertThat(announced).extracting(SeismicEventReported::igpCode).doesNotHaveDuplicates().contains("2026-838");
        SeismicEventReported latest = announced.get(announced.size() - 1);
        assertThat(latest.igpCode()).isEqualTo("2026-838");
        assertThat(latest.magnitude()).isEqualTo(4.5);
        assertThat(latest.reportedAt()).isEqualTo(NOW);
        assertThat(announced).extracting(SeismicEventReported::eventId).doesNotHaveDuplicates();
    }

    @Test
    void aRevisedReportIsAnnouncedWithItsNewValues() {
        answer = () -> List.of(reported("2026-900", 4.6, NOW.minusSeconds(120)));
        service.sync();
        answer = () -> List.of(reported("2026-900", 4.8, NOW.minusSeconds(120)));

        service.sync();

        assertThat(announced).extracting(SeismicEventReported::magnitude).containsExactly(4.6, 4.8);
    }

    @Test
    void theLatestStoredEventIsAnnouncedAgainOnRequest() {
        service.sync();
        announced.clear();

        service.announceLatest();

        assertThat(announced).extracting(SeismicEventReported::igpCode).containsExactly("2026-838");
    }

    @Test
    void nothingIsAnnouncedWhenNoEventIsStored() {
        service.announceLatest();

        assertThat(announced).isEmpty();
    }

    @Test
    void anUnavailableIgpKeepsTheStoredEventsAndCountsTheFailures() {
        service.sync();
        answer = () -> {
            throw new ReportedEventsUnavailableException("Circuit open: the IGP is not called for now", null);
        };

        assertThat(service.sync().available()).isFalse();
        service.sync();

        FeedSyncStatus status = statuses.find("IGP-CENSIS").orElseThrow();
        assertThat(status.lastSuccessAt()).isEqualTo(NOW);
        assertThat(status.consecutiveFailures()).isEqualTo(2);
        assertThat(status.lastError()).isEqualTo("Circuit open: the IGP is not called for now");
        assertThat(events.size()).isEqualTo(20);
    }

    @Test
    void aSuccessfulSyncClearsTheFailures() {
        answer = () -> {
            throw new ReportedEventsUnavailableException("IGP query failed: IllegalStateException", null);
        };
        service.sync();
        answer = ReportedEventsSyncServiceTest::realFixture;

        service.sync();

        assertThat(statuses.find("IGP-CENSIS").orElseThrow())
                .isEqualTo(new FeedSyncStatus("IGP-CENSIS", NOW, NOW, 0, null));
    }

    @Test
    void theStoredInstantsHaveNoFractionOfASecond() {
        service = new ReportedEventsSyncService(source(), events, statuses, correlation, announced::add,
                Clock.fixed(NOW.plusNanos(122_094_500), ZoneOffset.UTC), 4.5, RETENTION);

        service.sync();

        assertThat(statuses.find("IGP-CENSIS").orElseThrow().lastSuccessAt()).isEqualTo(NOW);
    }

    private ReportedEventsSyncService service(double minMagnitude) {
        return new ReportedEventsSyncService(source(), events, statuses, correlation, announced::add,
                Clock.fixed(NOW, ZoneOffset.UTC), minMagnitude, RETENTION);
    }

    private ReportedEventsSource source() {
        return new ReportedEventsSource() {
            @Override
            public String feed() {
                return "IGP-CENSIS";
            }

            @Override
            public List<SeismicEvent> fetchLatest() {
                return answer.get();
            }
        };
    }

    private static SeismicEvent reported(String code, double magnitude, Instant occurredAt) {
        return new SeismicEvent(code, magnitude, SeismicEvent.IGP_MAGNITUDE_SCALE, occurredAt, -12.05, -77.12, 30.0,
                "Callao", new IgpReport(code, null, "Superficial", null, "LIMA"));
    }

    private static List<SeismicEvent> realFixture() {
        FixtureArcGisQueryOperation fixture = new FixtureArcGisQueryOperation(
                new ObjectMapper(), new ClassPathResource("igp/reported-events.json"), false);
        return new IgpReportedEventMapper().toDomain(fixture.query());
    }
}
