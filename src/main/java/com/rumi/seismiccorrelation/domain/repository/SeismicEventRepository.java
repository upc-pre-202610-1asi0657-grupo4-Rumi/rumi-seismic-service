package com.rumi.seismiccorrelation.domain.repository;

import com.rumi.seismiccorrelation.domain.model.SeismicEvent;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SeismicEventRepository {

    /**
     * Stores the event and returns it with its stored id. An id that is a UUID is kept (an event already
     * stored under that id is replaced); any other id (an IGP code) is replaced by a new UUID.
     */
    SeismicEvent save(SeismicEvent event);

    /** The stored event of an IGP report. */
    Optional<SeismicEvent> findByIgpCode(String igpCode);

    /** The limit events that occurred last, newest first. */
    List<SeismicEvent> findRecent(int limit);

    /** A stored event with the same occurrence time, magnitude and epicenter. */
    Optional<SeismicEvent> findSameOccurrence(SeismicEvent event);

    Optional<SeismicEvent> findById(UUID id);

    /** The stored event that occurred last. */
    Optional<SeismicEvent> findLatest();

    /** Events that occurred between from and to (both inclusive, both optional), newest first. */
    List<SeismicEvent> findOccurredBetween(Instant from, Instant to);
}
