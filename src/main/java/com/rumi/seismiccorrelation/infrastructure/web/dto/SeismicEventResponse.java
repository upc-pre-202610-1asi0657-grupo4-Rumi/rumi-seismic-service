package com.rumi.seismiccorrelation.infrastructure.web.dto;

import com.rumi.seismiccorrelation.domain.model.IgpReport;
import com.rumi.seismiccorrelation.domain.model.SeismicEvent;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Seismic event reported by the IGP and stored by Rumi")
public record SeismicEventResponse(
        @Schema(description = "Id of the stored event", example = "1b2c3d4e-5f60-4718-8293-a4b5c6d7e8f9")
        UUID id,
        @Schema(description = "IGP code of the report; null for events stored before it was kept",
                example = "2026-836", nullable = true)
        String igpCode,
        @Schema(description = "Number of the IGP report in its year", example = "836", nullable = true)
        Integer reportNumber,
        @Schema(description = "When the earthquake occurred", example = "2026-11-28T02:55:34Z")
        Instant occurredAt,
        MagnitudeResponse magnitude,
        EpicenterResponse epicenter,
        @Schema(description = "Depth in km", example = "68", nullable = true)
        Double depthKm,
        @Schema(description = "Depth class given by the IGP: Superficial, Intermedio or Profundo",
                example = "Intermedio", nullable = true)
        String depthClass,
        @Schema(description = "Modified Mercalli intensity reported by the IGP", example = "II-III Tacna",
                nullable = true)
        String intensity,
        @Schema(description = "Department of the epicenter; OCEANO at sea", example = "OCEANO", nullable = true)
        String region,
        @Schema(description = "Agency that reported the event", example = "IGP")
        String source
) {
    @Schema(description = "Magnitude of the event")
    public record MagnitudeResponse(
            @Schema(description = "Magnitude value", example = "4.4")
            double value,
            @Schema(description = "Magnitude scale; M when the IGP does not give one", example = "M")
            String scale
    ) {
    }

    @Schema(description = "Epicenter of the event")
    public record EpicenterResponse(
            @Schema(description = "Latitude in degrees", example = "-18.95", nullable = true)
            Double latitude,
            @Schema(description = "Longitude in degrees", example = "-70.52", nullable = true)
            Double longitude,
            @Schema(description = "Reference of the epicenter", example = "108 km al S de Tacna, Tacna - Tacna",
                    nullable = true)
            String description
    ) {
    }

    public static SeismicEventResponse fromDomain(SeismicEvent event) {
        IgpReport report = event.getIgpReport().orElse(null);
        return new SeismicEventResponse(
                UUID.fromString(event.getId()),
                report == null ? null : report.code(),
                report == null ? null : report.reportNumber(),
                event.getOccurredAt(),
                new MagnitudeResponse(event.getMagnitude(), event.getMagnitudeScale()),
                new EpicenterResponse(
                        finiteOrNull(event.getLatitude()),
                        finiteOrNull(event.getLongitude()),
                        event.getEpicenterDescription()
                ),
                finiteOrNull(event.getDepth()),
                report == null ? null : report.depthClass(),
                report == null ? null : report.intensity(),
                report == null ? null : report.region(),
                event.getSource()
        );
    }

    private static Double finiteOrNull(double value) {
        return Double.isFinite(value) ? value : null;
    }
}
