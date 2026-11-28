package com.rumi.seismiccorrelation.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Seismic event reported by the IGP. Before it is stored, {@code id} is the IGP code of the
 * event; once stored, it is the UUID assigned by this service.
 */
public final class SeismicEvent {

    public static final String DEFAULT_MAGNITUDE_SCALE = "Mw";
    /** The IGP does not say which magnitude scale it reports, so its events use the generic "M". */
    public static final String IGP_MAGNITUDE_SCALE = "M";
    public static final String IGP_SOURCE = "IGP";

    private final String id;
    private final double magnitude;
    private final String magnitudeScale;
    private final Instant occurredAt;
    private final double latitude;
    private final double longitude;
    private final double depth;
    private final String epicenterDescription;
    private final IgpReport igpReport;

    public SeismicEvent(
            String id,
            double magnitude,
            Instant occurredAt,
            double latitude,
            double longitude,
            double depth
    ) {
        this(id, magnitude, DEFAULT_MAGNITUDE_SCALE, occurredAt, latitude, longitude, depth, null);
    }

    public SeismicEvent(
            String id,
            double magnitude,
            String magnitudeScale,
            Instant occurredAt,
            double latitude,
            double longitude,
            double depth,
            String epicenterDescription
    ) {
        this(id, magnitude, magnitudeScale, occurredAt, latitude, longitude, depth, epicenterDescription, null);
    }

    public SeismicEvent(
            String id,
            double magnitude,
            String magnitudeScale,
            Instant occurredAt,
            double latitude,
            double longitude,
            double depth,
            String epicenterDescription,
            IgpReport igpReport
    ) {
        this.id = Objects.requireNonNull(id, "Seismic event id is required");
        this.magnitude = magnitude;
        this.magnitudeScale = magnitudeScale == null || magnitudeScale.isBlank()
                ? DEFAULT_MAGNITUDE_SCALE
                : magnitudeScale;
        this.occurredAt = Objects.requireNonNull(occurredAt, "Occurrence time is required");
        this.latitude = latitude;
        this.longitude = longitude;
        this.depth = depth;
        this.epicenterDescription = epicenterDescription;
        this.igpReport = igpReport;
    }

    /**
     * True when a new report of this event (same IGP code) changes any of its data, for example a revised
     * magnitude or reference.
     */
    public boolean isRevisedBy(SeismicEvent reported) {
        return Double.compare(magnitude, reported.magnitude) != 0
                || !magnitudeScale.equals(reported.magnitudeScale)
                || !occurredAt.equals(reported.occurredAt)
                || Double.compare(latitude, reported.latitude) != 0
                || Double.compare(longitude, reported.longitude) != 0
                || Double.compare(depth, reported.depth) != 0
                || !Objects.equals(epicenterDescription, reported.epicenterDescription)
                || !Objects.equals(igpReport, reported.igpReport);
    }

    /** This stored event (same id) with the data of a newer report of the IGP. */
    public SeismicEvent revisedWith(SeismicEvent reported) {
        return new SeismicEvent(id, reported.magnitude, reported.magnitudeScale, reported.occurredAt,
                reported.latitude, reported.longitude, reported.depth, reported.epicenterDescription,
                reported.igpReport);
    }

    /** Same occurrence time, magnitude and epicenter: the IGP reported the same event again. */
    public boolean isSameOccurrenceAs(SeismicEvent other) {
        return occurredAt.equals(other.occurredAt)
                && Double.compare(magnitude, other.magnitude) == 0
                && Double.compare(latitude, other.latitude) == 0
                && Double.compare(longitude, other.longitude) == 0;
    }

    public String getId() {
        return id;
    }

    public double getMagnitude() {
        return magnitude;
    }

    public String getMagnitudeScale() {
        return magnitudeScale;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    /** Depth in km as reported by the IGP; NaN when it is unknown. */
    public double getDepth() {
        return depth;
    }

    public String getEpicenterDescription() {
        return epicenterDescription;
    }

    /** The IGP report of the event; empty for events stored before the IGP code was kept. */
    public Optional<IgpReport> getIgpReport() {
        return Optional.ofNullable(igpReport);
    }

    public Optional<String> getIgpCode() {
        return getIgpReport().map(IgpReport::code);
    }

    /** Every event comes from the IGP feed for now. */
    public String getSource() {
        return IGP_SOURCE;
    }
}
