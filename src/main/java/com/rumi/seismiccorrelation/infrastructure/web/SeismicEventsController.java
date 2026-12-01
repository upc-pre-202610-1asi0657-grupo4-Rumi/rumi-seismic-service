package com.rumi.seismiccorrelation.infrastructure.web;

import com.rumi.seismiccorrelation.application.SeismicEventApplicationService;
import com.rumi.seismiccorrelation.infrastructure.web.dto.RecentSeismicEventsResponse;
import com.rumi.seismiccorrelation.infrastructure.web.dto.SeismicEventResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping(value = "/api/v1/seismic-events", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Seismic events", description = "Earthquakes reported by the IGP (US13)")
public class SeismicEventsController {

    private final SeismicEventApplicationService applicationService;

    public SeismicEventsController(SeismicEventApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @GetMapping("/recent")
    @Operation(
            summary = "List the latest earthquakes reported by the IGP, for the dashboards",
            description = "US13. Reads the database only: the service reads the IGP every 60 s and stores its "
                    + "reports, so this answer does not depend on the IGP being up (QA-05). lastSyncAt is the "
                    + "last successful read of the IGP and stale is true when it was never read or not read "
                    + "for a while. For administrators and residents."
    )
    @ApiResponse(
            responseCode = "200",
            description = "Stored events newest first, with the state of the synchronization",
            content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = RecentSeismicEventsResponse.class),
                    examples = @ExampleObject(
                            name = "recentEvents",
                            summary = "Two recent earthquakes",
                            value = OpenApiExamples.RECENT_SEISMIC_EVENTS
                    )
            )
    )
    @ApiResponse(
            responseCode = "400",
            description = "limit is not between 1 and 50",
            content = @Content(
                    mediaType = OpenApiExamples.PROBLEM_JSON,
                    schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject(
                            name = "limitOutOfRange",
                            summary = "limit out of range",
                            value = OpenApiExamples.ERROR_LIMIT_OUT_OF_RANGE
                    )
            )
    )
    public RecentSeismicEventsResponse recentEvents(
            @Parameter(hidden = true) @CurrentGatewayUser GatewayUser user,
            @Parameter(description = "How many events to return, from 1 to 50", example = "20")
            @RequestParam(defaultValue = "20") int limit
    ) {
        user.requireBuildingRole();
        return RecentSeismicEventsResponse.fromApplication(applicationService.recentEvents(limit));
    }

    @GetMapping("/latest")
    @Operation(
            summary = "Get the latest stored seismic event reported by the IGP",
            description = "US13. Returns the stored event that occurred last. It reads the database only and "
                    + "does not call the IGP; 503 only while nothing has been stored yet."
    )
    @ApiResponse(
            responseCode = "200",
            description = "Latest stored event",
            content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = SeismicEventResponse.class),
                    examples = @ExampleObject(
                            name = "latestEvent",
                            summary = "Earthquake south of Tacna",
                            value = OpenApiExamples.SEISMIC_EVENT
                    )
            )
    )
    @ApiResponse(
            responseCode = "503",
            description = "No event has been stored yet (the IGP has not been read successfully)",
            headers = @Header(name = "Retry-After", description = "Seconds to wait before retrying",
                    schema = @Schema(type = "integer", example = "60")),
            content = @Content(
                    mediaType = OpenApiExamples.PROBLEM_JSON,
                    schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject(
                            name = "igpUnavailable",
                            summary = "Nothing stored yet",
                            value = OpenApiExamples.ERROR_IGP_UNAVAILABLE
                    )
            )
    )
    public SeismicEventResponse getLatestEvent(@Parameter(hidden = true) @CurrentGatewayUser GatewayUser user) {
        user.requireBuildingRole();
        return SeismicEventResponse.fromDomain(applicationService.getLatestEvent());
    }

    @GetMapping
    @Operation(
            summary = "List the stored seismic events",
            description = "US13. Returns the events stored by Rumi, newest first. from and to are optional "
                    + "ISO-8601 instants, both inclusive; without them every stored event is returned. "
                    + "This endpoint reads the database only and does not call the IGP."
    )
    @ApiResponse(
            responseCode = "200",
            description = "Stored events, newest first (empty list if there are none in the range)",
            content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    array = @ArraySchema(schema = @Schema(implementation = SeismicEventResponse.class)),
                    examples = @ExampleObject(
                            name = "seismicEvents",
                            summary = "Two stored events",
                            value = OpenApiExamples.SEISMIC_EVENTS
                    )
            )
    )
    @ApiResponse(
            responseCode = "400",
            description = "from or to is not an ISO-8601 instant, or from is after to",
            content = @Content(
                    mediaType = OpenApiExamples.PROBLEM_JSON,
                    schema = @Schema(implementation = ProblemDetail.class),
                    examples = {
                            @ExampleObject(
                                    name = "malformedFrom",
                                    summary = "from is not an ISO-8601 instant",
                                    value = OpenApiExamples.ERROR_MALFORMED_FROM
                            ),
                            @ExampleObject(
                                    name = "reversedRange",
                                    summary = "from is after to",
                                    value = OpenApiExamples.ERROR_REVERSED_RANGE
                            )
                    }
            )
    )
    public List<SeismicEventResponse> listEvents(
            @Parameter(hidden = true) @CurrentGatewayUser GatewayUser user,
            @Parameter(description = "Earliest occurrence time, inclusive (ISO-8601 instant, optional)",
                    example = "2026-10-01T00:00:00Z")
            @RequestParam(required = false) Instant from,
            @Parameter(description = "Latest occurrence time, inclusive (ISO-8601 instant, optional)",
                    example = "2026-10-07T00:00:00Z")
            @RequestParam(required = false) Instant to
    ) {
        user.requireBuildingRole();
        return applicationService.listEvents(from, to).stream()
                .map(SeismicEventResponse::fromDomain)
                .toList();
    }
}
