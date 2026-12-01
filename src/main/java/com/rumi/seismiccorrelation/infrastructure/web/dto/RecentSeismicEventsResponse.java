package com.rumi.seismiccorrelation.infrastructure.web.dto;

import com.rumi.seismiccorrelation.application.SeismicEventApplicationService.RecentSeismicEvents;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "Latest earthquakes reported by the IGP, as stored by Rumi, for the dashboards")
public record RecentSeismicEventsResponse(
        @Schema(description = "Feed the events come from", example = "IGP-CENSIS")
        String feed,
        @Schema(description = "Last time the IGP was read successfully; null if it never was",
                example = "2026-11-28T17:46:10Z", nullable = true)
        Instant lastSyncAt,
        @Schema(description = "True when the IGP was never read or not read for a while (rumi.igp.stale-after): "
                + "the events may be missing the latest earthquakes", example = "false")
        boolean stale,
        @Schema(description = "Events newest first")
        List<SeismicEventResponse> events
) {
    public static RecentSeismicEventsResponse fromApplication(RecentSeismicEvents recent) {
        return new RecentSeismicEventsResponse(
                recent.feed(),
                recent.lastSyncAt(),
                recent.stale(),
                recent.events().stream().map(SeismicEventResponse::fromDomain).toList()
        );
    }
}
