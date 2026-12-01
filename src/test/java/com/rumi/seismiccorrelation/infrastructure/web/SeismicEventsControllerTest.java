package com.rumi.seismiccorrelation.infrastructure.web;

import org.springframework.context.annotation.Import;
import com.rumi.seismiccorrelation.application.InvalidQueryException;
import com.rumi.seismiccorrelation.application.SeismicEventApplicationService;
import com.rumi.seismiccorrelation.application.SeismicEventApplicationService.RecentSeismicEvents;
import com.rumi.seismiccorrelation.application.SeismicFeedUnavailableException;
import com.rumi.seismiccorrelation.domain.model.IgpReport;
import com.rumi.seismiccorrelation.domain.model.SeismicEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SeismicEventsController.class)
@Import(AdministratorOfTheTestBuilding.class)
class SeismicEventsControllerTest {

    static final SeismicEvent EVENT = new SeismicEvent(
            "3d4e5f60-7182-4a93-b4c5-d6e7f8a9b0c1", 4.4, "M", Instant.parse("2026-11-28T02:55:34Z"),
            -18.95, -70.52, 68.0, "108 km al S de Tacna, Tacna - Tacna",
            new IgpReport("2026-836", 836, "Intermedio", "II-III Tacna", "OCEANO"));
    static final SeismicEvent NEWER_EVENT = new SeismicEvent(
            "4e5f6071-8293-4ba4-85d6-e7f8a9b0c1d2", 4.5, "M", Instant.parse("2026-11-28T17:45:44Z"),
            -7.28, -81.01, 24.0, "128 km al O de Pimentel, Chiclayo - Lambayeque",
            new IgpReport("2026-838", 838, "Superficial", "III Pimentel", "OCEANO"));
    static final SeismicEvent LEGACY_EVENT = new SeismicEvent(
            "2c3d4e5f-6071-4829-93a4-b5c6d7e8f9a0", 4.2, "ML", Instant.parse("2026-10-03T22:10:05Z"),
            -14.07, -75.73, Double.NaN, "Ica, 20 km W");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SeismicEventApplicationService applicationService;

    @Test
    void returnsTheLatestEvent() throws Exception {
        when(applicationService.getLatestEvent()).thenReturn(EVENT);

        mockMvc.perform(get("/api/v1/seismic-events/latest"))
                .andExpect(status().isOk())
                .andExpect(content().json(OpenApiExamples.SEISMIC_EVENT, true));
    }

    @Test
    void returnsTheRecentEventsWithTheStateOfTheSync() throws Exception {
        when(applicationService.recentEvents(20)).thenReturn(new RecentSeismicEvents(
                "IGP-CENSIS", Instant.parse("2026-11-28T17:46:10Z"), false, List.of(NEWER_EVENT, EVENT)));

        mockMvc.perform(get("/api/v1/seismic-events/recent"))
                .andExpect(status().isOk())
                .andExpect(content().json(OpenApiExamples.RECENT_SEISMIC_EVENTS, true));
    }

    @Test
    void passesTheLimitOfRecentEvents() throws Exception {
        when(applicationService.recentEvents(5)).thenReturn(new RecentSeismicEvents("IGP-CENSIS", null, true, List.of()));

        mockMvc.perform(get("/api/v1/seismic-events/recent").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"feed": "IGP-CENSIS", "lastSyncAt": null, "stale": true, "events": []}""", true));
    }

    @Test
    void returns400WhenTheLimitIsOutOfRange() throws Exception {
        when(applicationService.recentEvents(51))
                .thenThrow(new InvalidQueryException("limit must be between 1 and 50"));

        mockMvc.perform(get("/api/v1/seismic-events/recent").param("limit", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(content().json(OpenApiExamples.ERROR_LIMIT_OUT_OF_RANGE, true));
    }

    @Test
    void returns400WhenTheLimitIsNotANumber() throws Exception {
        mockMvc.perform(get("/api/v1/seismic-events/recent").param("limit", "many"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("limit must be a valid int"));
        verifyNoInteractions(applicationService);
    }

    @Test
    void returns503WhileNothingIsStored() throws Exception {
        when(applicationService.getLatestEvent()).thenThrow(new SeismicFeedUnavailableException());

        mockMvc.perform(get("/api/v1/seismic-events/latest"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Service Unavailable"))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(content().json(OpenApiExamples.ERROR_IGP_UNAVAILABLE, true));
    }

    @Test
    void listsTheStoredEventsInTheRange() throws Exception {
        when(applicationService.listEvents(
                Instant.parse("2026-10-01T00:00:00Z"), Instant.parse("2026-10-07T00:00:00Z")))
                .thenReturn(List.of(EVENT, LEGACY_EVENT));

        mockMvc.perform(get("/api/v1/seismic-events")
                        .param("from", "2026-10-01T00:00:00Z")
                        .param("to", "2026-10-07T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(content().json(OpenApiExamples.SEISMIC_EVENTS, true));
    }

    @Test
    void listsEveryStoredEventWithoutBounds() throws Exception {
        when(applicationService.listEvents(null, null)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/seismic-events"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void returns400WhenADateIsMalformed() throws Exception {
        mockMvc.perform(get("/api/v1/seismic-events").param("from", "06/10/2026"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail")
                        .value("from must be an ISO-8601 instant, for example 2026-10-06T15:30:00Z"));
        verifyNoInteractions(applicationService);
    }

    @Test
    void returns400WhenTheRangeIsReversed() throws Exception {
        when(applicationService.listEvents(
                Instant.parse("2026-10-07T00:00:00Z"), Instant.parse("2026-10-01T00:00:00Z")))
                .thenThrow(new InvalidQueryException("from must not be after to"));

        mockMvc.perform(get("/api/v1/seismic-events")
                        .param("from", "2026-10-07T00:00:00Z")
                        .param("to", "2026-10-01T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("from must not be after to"));
    }
}
