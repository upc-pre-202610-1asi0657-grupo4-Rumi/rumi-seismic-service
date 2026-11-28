package com.rumi.seismiccorrelation.application;

import com.rumi.seismiccorrelation.domain.model.SeismicEvent;
import com.rumi.seismiccorrelation.domain.repository.SeismicEventRepository;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** SeismicEventRepository in memory with the unique IGP code of the real table. */
class InMemorySeismicEventRepository implements SeismicEventRepository {

    private final Map<UUID, SeismicEvent> events = new LinkedHashMap<>();

    @Override
    public SeismicEvent save(SeismicEvent event) {
        UUID id = storedIdOf(event);
        event.getIgpCode().ifPresent(code -> findByIgpCode(code)
                .filter(other -> !other.getId().equals(id.toString()))
                .ifPresent(other -> {
                    throw new DataIntegrityViolationException("uk_seismic_events_igp_code");
                }));
        SeismicEvent stored = new SeismicEvent(id.toString(), event.getMagnitude(), event.getMagnitudeScale(),
                event.getOccurredAt(), event.getLatitude(), event.getLongitude(), event.getDepth(),
                event.getEpicenterDescription(), event.getIgpReport().orElse(null));
        events.put(id, stored);
        return stored;
    }

    @Override
    public Optional<SeismicEvent> findByIgpCode(String igpCode) {
        return events.values().stream().filter(event -> event.getIgpCode().filter(igpCode::equals).isPresent())
                .findFirst();
    }

    @Override
    public List<SeismicEvent> findRecent(int limit) {
        return events.values().stream().sorted(newestFirst()).limit(limit).toList();
    }

    @Override
    public Optional<SeismicEvent> findSameOccurrence(SeismicEvent event) {
        return events.values().stream().filter(event::isSameOccurrenceAs).findFirst();
    }

    @Override
    public Optional<SeismicEvent> findById(UUID id) {
        return Optional.ofNullable(events.get(id));
    }

    @Override
    public Optional<SeismicEvent> findLatest() {
        return events.values().stream().sorted(newestFirst()).findFirst();
    }

    @Override
    public List<SeismicEvent> findOccurredBetween(Instant from, Instant to) {
        return events.values().stream()
                .filter(event -> from == null || !event.getOccurredAt().isBefore(from))
                .filter(event -> to == null || !event.getOccurredAt().isAfter(to))
                .sorted(newestFirst())
                .toList();
    }

    int size() {
        return events.size();
    }

    private static Comparator<SeismicEvent> newestFirst() {
        return Comparator.comparing(SeismicEvent::getOccurredAt).reversed();
    }

    private static UUID storedIdOf(SeismicEvent event) {
        try {
            return UUID.fromString(event.getId());
        } catch (IllegalArgumentException igpCode) {
            return UUID.randomUUID();
        }
    }
}
