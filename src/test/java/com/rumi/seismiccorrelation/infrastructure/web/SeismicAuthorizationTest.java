package com.rumi.seismiccorrelation.infrastructure.web;

import static org.mockito.Mockito.times;
import java.util.List;
import java.time.Instant;
import com.rumi.seismiccorrelation.application.RiskIndexQueryService;
import com.rumi.seismiccorrelation.application.SeismicEventApplicationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T11: the risk indexes of a building only for its administrator (X-Building-Id), and the earthquakes only for the
 * members of a building. Each test was written against the code before the fix and failed there: any administrator,
 * or anyone without headers, read the risk of any building.
 */
@WebMvcTest({RiskIndexesController.class, SeismicEventsController.class})
class SeismicAuthorizationTest {

    private static final UUID OWN = UUID.fromString(OpenApiExamples.BUILDING_ID);
    private static final UUID OTHER = UUID.fromString("9f8e7d6c-5b4a-4392-8170-6f5e4d3c2b1a");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RiskIndexQueryService queryService;

    @MockitoBean
    private SeismicEventApplicationService seismicEvents;

    @Test
    void withoutIdentityEveryRouteAnswersUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/buildings/{id}/risk-indexes/latest", OWN)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/risk-indexes/{id}/affected-zones", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/seismic-events/recent")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/seismic-events/latest")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/seismic-events")).andExpect(status().isUnauthorized());
        verifyNoInteractions(queryService, seismicEvents);
    }

    @Test
    void theRiskIndexOfAnotherBuildingIsForbidden() throws Exception {
        mockMvc.perform(as("ADMINISTRATOR", get("/api/v1/buildings/{id}/risk-indexes/latest", OTHER)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(queryService);
    }

    @Test
    void theAffectedZonesOfARiskIndexOfAnotherBuildingAreNotFound() throws Exception {
        UUID riskIndexId = UUID.randomUUID();
        when(queryService.findBuildingOfRiskIndex(riskIndexId)).thenReturn(Optional.of(OTHER));

        mockMvc.perform(as("ADMINISTRATOR", get("/api/v1/risk-indexes/{id}/affected-zones", riskIndexId)))
                .andExpect(status().isNotFound());
        verify(queryService, never()).getAffectedZones(any());
    }

    @Test
    void aResidentReadsTheEarthquakeHistoryByPeriodLikeTheAdministrator() throws Exception {
        Instant from = Instant.parse("2026-11-01T00:00:00Z");
        Instant to = Instant.parse("2026-11-30T23:59:59Z");
        when(seismicEvents.listEvents(from, to)).thenReturn(List.of());

        for (String role : List.of("RESIDENT", "ADMINISTRATOR")) {
            mockMvc.perform(as(role, get("/api/v1/seismic-events").param("from", from.toString())
                            .param("to", to.toString())))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(as("PLATFORM_SUPPORT", get("/api/v1/seismic-events"))).andExpect(status().isForbidden());
        verify(seismicEvents, times(2)).listEvents(from, to);
    }

    @Test
    void aResidentDoesNotReadRiskIndexesButReadsTheEarthquakes() throws Exception {
        mockMvc.perform(as("RESIDENT", get("/api/v1/buildings/{id}/risk-indexes/latest", OWN)))
                .andExpect(status().isForbidden());
        mockMvc.perform(as("PLATFORM_ADMIN", get("/api/v1/seismic-events/recent")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(queryService);
    }

    private static MockHttpServletRequestBuilder as(String role, MockHttpServletRequestBuilder request) {
        return request.header("X-User-Id", "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f").header("X-Role", role)
                .header("X-Building-Id", OWN.toString());
    }
}
