package com.rumi.seismiccorrelation.infrastructure.memory;

import com.rumi.seismiccorrelation.domain.model.RecentReading;
import com.rumi.seismiccorrelation.domain.repository.RecentReadingStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps the readings of the last {@code retention} in memory, at most {@code maxPerBuilding} per
 * building. The data is lost on restart and is not shared between instances.
 */
@Component
public class InMemoryRecentReadingStore implements RecentReadingStore {

    /**
     * Retention (30 min) x peak rate (40 readings/s) = 72 000, plus margin: a late IGP report still finds every
     * reading of its window. About 12 MB per building at the peak rate (see application.yml).
     */
    public static final int DEFAULT_MAX_READINGS_PER_BUILDING = 80_000;

    private final Clock clock;
    private final Duration retention;
    private final int maxPerBuilding;
    private final Map<UUID, Deque<RecentReading>> readingsByBuilding = new HashMap<>();

    public InMemoryRecentReadingStore(
            Clock clock,
            @Value("${rumi.correlation.retention:30m}") Duration retention,
            @Value("${rumi.correlation.max-readings-per-building:" + DEFAULT_MAX_READINGS_PER_BUILDING + "}")
            int maxPerBuilding
    ) {
        this.clock = clock;
        this.retention = retention;
        this.maxPerBuilding = maxPerBuilding;
    }

    @Override
    public synchronized void add(RecentReading reading) {
        Deque<RecentReading> readings = readingsByBuilding.computeIfAbsent(reading.buildingId(), id -> new ArrayDeque<>());
        readings.addLast(reading);
        while (readings.size() > maxPerBuilding) {
            readings.removeFirst();
        }
        evictExpired();
    }

    @Override
    public synchronized List<RecentReading> findBetween(UUID buildingId, Instant from, Instant to) {
        evictExpired();
        return readingsByBuilding.getOrDefault(buildingId, new ArrayDeque<>()).stream()
                .filter(reading -> isBetween(reading, from, to))
                .toList();
    }

    @Override
    public synchronized Set<UUID> findBuildingsWithReadingsBetween(Instant from, Instant to) {
        evictExpired();
        Set<UUID> buildings = new LinkedHashSet<>();
        readingsByBuilding.forEach((buildingId, readings) -> {
            if (readings.stream().anyMatch(reading -> isBetween(reading, from, to))) {
                buildings.add(buildingId);
            }
        });
        return buildings;
    }

    /**
     * Readings are kept in arrival order, so the expired ones are at the head: removing them from there is
     * O(1) per reading instead of scanning up to 80 000 readings on every add. A reading that arrives out of
     * order stays until it reaches the head; findBetween filters by time anyway, and maxPerBuilding bounds memory.
     */
    private void evictExpired() {
        Instant oldestKept = clock.instant().minus(retention);
        readingsByBuilding.values().forEach(readings -> {
            while (!readings.isEmpty() && readings.peekFirst().recordedAt().isBefore(oldestKept)) {
                readings.removeFirst();
            }
        });
        readingsByBuilding.values().removeIf(Deque::isEmpty);
    }

    private static boolean isBetween(RecentReading reading, Instant from, Instant to) {
        return !reading.recordedAt().isBefore(from) && !reading.recordedAt().isAfter(to);
    }
}
