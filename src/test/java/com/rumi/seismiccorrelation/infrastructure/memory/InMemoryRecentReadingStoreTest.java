package com.rumi.seismiccorrelation.infrastructure.memory;

import com.rumi.seismiccorrelation.domain.model.RecentReading;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.core.io.ClassPathResource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryRecentReadingStoreTest {

    static final Instant NOW = Instant.parse("2026-10-06T15:35:00Z");
    static final UUID BUILDING_ID = UUID.fromString("7a9b3c1d-2e4f-4b6a-8c0d-1e2f3a4b5c6d");

    private final InMemoryRecentReadingStore store =
            new InMemoryRecentReadingStore(Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofMinutes(30), 3);

    @Test
    void findsTheReadingsOfABuildingInAnInclusiveRange() {
        store.add(reading(BUILDING_ID, "2026-10-06T15:29:41Z"));
        store.add(reading(BUILDING_ID, "2026-10-06T15:32:00Z"));
        store.add(reading(BUILDING_ID, "2026-10-06T15:34:42Z"));
        store.add(reading(UUID.randomUUID(), "2026-10-06T15:30:00Z"));

        assertThat(store.findBetween(BUILDING_ID,
                Instant.parse("2026-10-06T15:29:41Z"), Instant.parse("2026-10-06T15:32:00Z")))
                .extracting(RecentReading::recordedAt)
                .containsExactly(Instant.parse("2026-10-06T15:29:41Z"), Instant.parse("2026-10-06T15:32:00Z"));
    }

    @Test
    void forgetsReadingsOlderThanTheRetention() {
        store.add(reading(BUILDING_ID, "2026-10-06T15:04:59Z"));
        store.add(reading(BUILDING_ID, "2026-10-06T15:05:00Z"));

        assertThat(store.findBetween(BUILDING_ID, Instant.EPOCH, NOW)).extracting(RecentReading::recordedAt)
                .containsExactly(Instant.parse("2026-10-06T15:05:00Z"));
    }

    @Test
    void keepsAtMostTheConfiguredNumberOfReadingsPerBuilding() {
        for (int second = 0; second < 5; second++) {
            store.add(reading(BUILDING_ID, "2026-10-06T15:30:0" + second + "Z"));
        }

        assertThat(store.findBetween(BUILDING_ID, Instant.EPOCH, NOW)).hasSize(3);
    }

    @Test
    void listsTheBuildingsWithReadingsInARange() {
        UUID otherBuilding = UUID.randomUUID();
        store.add(reading(BUILDING_ID, "2026-10-06T15:30:00Z"));
        store.add(reading(otherBuilding, "2026-10-06T15:20:00Z"));

        assertThat(store.findBuildingsWithReadingsBetween(
                Instant.parse("2026-10-06T15:29:41Z"), Instant.parse("2026-10-06T15:34:41Z")))
                .containsExactly(BUILDING_ID);
    }

    // --- Capacity at the peak rate of 40 readings per second, with the values of application.yml

    private static final int PEAK_READINGS_PER_SECOND = 40;
    private static final Duration BETWEEN_READINGS = Duration.ofMillis(1000 / PEAK_READINGS_PER_SECOND);

    @Test
    void aFullCorrelationWindowAtPeakRateKeepsEveryReading() {
        Duration window = configuredDuration("rumi.correlation.window");
        int readingsInWindow = (int) (window.toSeconds() * PEAK_READINGS_PER_SECOND);
        Instant windowStart = NOW.minus(window);
        InMemoryRecentReadingStore configured = new InMemoryRecentReadingStore(
                Clock.fixed(NOW, ZoneOffset.UTC), configuredDuration("rumi.correlation.retention"),
                configuredMaxReadingsPerBuilding());

        for (int i = 0; i < readingsInWindow; i++) {
            configured.add(reading(BUILDING_ID, windowStart.plus(BETWEEN_READINGS.multipliedBy(i))));
        }

        assertThat(readingsInWindow).isEqualTo(12_000);
        assertThat(configured.findBetween(BUILDING_ID, windowStart, NOW)).hasSize(readingsInWindow);
    }

    @Test
    void aLateIgpReportStillFindsEveryReadingOfItsWindow() {
        Duration window = configuredDuration("rumi.correlation.window");
        Duration retention = configuredDuration("rumi.correlation.retention");
        Instant occurredAt = NOW;
        MovingClock clock = new MovingClock(occurredAt);
        InMemoryRecentReadingStore configured =
                new InMemoryRecentReadingStore(clock, retention, configuredMaxReadingsPerBuilding());

        // Readings keep arriving at the peak rate until the IGP report comes, just inside the retention.
        Instant reportArrives = occurredAt.plus(retention).minusSeconds(60);
        for (Instant at = occurredAt; at.isBefore(reportArrives); at = at.plus(BETWEEN_READINGS)) {
            clock.set(at);
            configured.add(reading(BUILDING_ID, at));
        }
        clock.set(reportArrives);

        assertThat(configured.findBetween(BUILDING_ID, occurredAt, occurredAt.plus(window)))
                .hasSize((int) (window.toSeconds() * PEAK_READINGS_PER_SECOND) + 1);
    }

    @Test
    void theCodeDefaultMatchesTheConfiguration() {
        assertThat(InMemoryRecentReadingStore.DEFAULT_MAX_READINGS_PER_BUILDING)
                .isEqualTo(configuredMaxReadingsPerBuilding());
    }

    private static int configuredMaxReadingsPerBuilding() {
        return Integer.parseInt(applicationYml().getProperty("rumi.correlation.max-readings-per-building"));
    }

    private static Duration configuredDuration(String property) {
        return DurationStyle.detectAndParse(applicationYml().getProperty(property));
    }

    private static Properties applicationYml() {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        return Objects.requireNonNull(yaml.getObject());
    }

    private static RecentReading reading(UUID buildingId, String recordedAt) {
        return reading(buildingId, Instant.parse(recordedAt));
    }

    private static RecentReading reading(UUID buildingId, Instant recordedAt) {
        return new RecentReading(buildingId, "FLOOR-3-NORTH", recordedAt, 0.42);
    }

    private static final class MovingClock extends Clock {

        private Instant now;

        MovingClock(Instant now) {
            this.now = now;
        }

        void set(Instant instant) {
            now = instant;
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
