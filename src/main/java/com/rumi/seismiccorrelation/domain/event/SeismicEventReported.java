package com.rumi.seismiccorrelation.domain.event;

import com.rumi.seismiccorrelation.domain.model.SeismicEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * An earthquake reported by the IGP was stored or revised by the sync (T10b). Notification keeps the latest one for
 * its "latest earthquake" SMS template, so the platform never calls Seismic or the IGP to compose it.
 *
 * @param eventId    unique per publication
 * @param igpCode    code of the IGP report, for example "2026-836"
 * @param depthKm    null when the IGP did not report it
 * @param reference  the place as written by the IGP, for example "108 km al S de Tacna, Tacna - Tacna"
 * @param occurredAt when the earthquake happened
 * @param reportedAt when Rumi stored or revised the report
 */
public record SeismicEventReported(
        UUID eventId,
        String igpCode,
        double magnitude,
        String reference,
        double latitude,
        double longitude,
        Double depthKm,
        Instant occurredAt,
        Instant reportedAt
) {

    public static SeismicEventReported of(SeismicEvent event, Instant reportedAt) {
        String code = event.getIgpCode().orElseThrow(() -> new IllegalArgumentException(
                "Only an event with its IGP code is announced"));
        Double depth = Double.isNaN(event.getDepth()) ? null : event.getDepth();
        return new SeismicEventReported(UUID.randomUUID(), code, event.getMagnitude(),
                event.getEpicenterDescription(), event.getLatitude(), event.getLongitude(), depth,
                event.getOccurredAt(), reportedAt);
    }
}
