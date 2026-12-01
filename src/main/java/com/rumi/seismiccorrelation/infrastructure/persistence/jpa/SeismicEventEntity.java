package com.rumi.seismiccorrelation.infrastructure.persistence.jpa;

import com.rumi.seismiccorrelation.domain.model.IgpReport;
import com.rumi.seismiccorrelation.domain.model.SeismicEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "seismic_events",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_seismic_events_occurrence",
                        columnNames = {"occurred_at", "magnitude_value", "epicenter_latitude", "epicenter_longitude"}
                ),
                @UniqueConstraint(name = "uk_seismic_events_igp_code", columnNames = "igp_code")
        }
)
public class SeismicEventEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "magnitude_value", nullable = false)
    private double magnitudeValue;

    @Column(name = "magnitude_scale", nullable = false, length = 10)
    private String magnitudeScale;

    @Column(name = "epicenter_latitude")
    private Double epicenterLatitude;

    @Column(name = "epicenter_longitude")
    private Double epicenterLongitude;

    @Column(name = "epicenter_description", length = 150)
    private String epicenterDescription;

    @Column(name = "source", nullable = false, length = 50)
    private String source;

    @Column(name = "depth_km")
    private Double depthKm;

    /** IGP code of the report, for example 2026-836. Null for events stored before it was kept. */
    @Column(name = "igp_code", length = 20)
    private String igpCode;

    @Column(name = "report_number")
    private Integer reportNumber;

    @Column(name = "depth_class", length = 20)
    private String depthClass;

    @Column(name = "intensity", length = 100)
    private String intensity;

    @Column(name = "region", length = 50)
    private String region;

    protected SeismicEventEntity() {
    }

    static SeismicEventEntity fromDomain(UUID id, SeismicEvent event) {
        SeismicEventEntity entity = new SeismicEventEntity();
        entity.id = id;
        entity.occurredAt = event.getOccurredAt();
        entity.magnitudeValue = event.getMagnitude();
        entity.magnitudeScale = event.getMagnitudeScale();
        entity.epicenterLatitude = event.getLatitude();
        entity.epicenterLongitude = event.getLongitude();
        entity.epicenterDescription = event.getEpicenterDescription();
        entity.source = event.getSource();
        entity.depthKm = Double.isFinite(event.getDepth()) ? event.getDepth() : null;
        event.getIgpReport().ifPresent(report -> {
            entity.igpCode = report.code();
            entity.reportNumber = report.reportNumber();
            entity.depthClass = report.depthClass();
            entity.intensity = report.intensity();
            entity.region = report.region();
        });
        return entity;
    }

    SeismicEvent toDomain() {
        return new SeismicEvent(
                id.toString(),
                magnitudeValue,
                magnitudeScale,
                occurredAt,
                epicenterLatitude == null ? Double.NaN : epicenterLatitude,
                epicenterLongitude == null ? Double.NaN : epicenterLongitude,
                depthKm == null ? Double.NaN : depthKm,
                epicenterDescription,
                igpCode == null ? null : new IgpReport(igpCode, reportNumber, depthClass, intensity, region)
        );
    }
}
