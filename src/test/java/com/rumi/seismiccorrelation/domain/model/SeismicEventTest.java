package com.rumi.seismiccorrelation.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class SeismicEventTest {

    static final String STORED_ID = "3d4e5f60-7182-4a93-b4c5-d6e7f8a9b0c1";

    @Test
    void theSameReportAgainIsNotARevision() {
        assertThat(tacna(STORED_ID, 4.4, "II-III Tacna").isRevisedBy(tacna("2026-836", 4.4, "II-III Tacna")))
                .isFalse();
    }

    @Test
    void aNewMagnitudeOrIntensityIsARevision() {
        SeismicEvent stored = tacna(STORED_ID, 4.4, "II-III Tacna");

        assertThat(stored.isRevisedBy(tacna("2026-836", 4.6, "II-III Tacna"))).isTrue();
        assertThat(stored.isRevisedBy(tacna("2026-836", 4.4, "III Tacna"))).isTrue();
    }

    @Test
    void aRevisionKeepsTheStoredId() {
        SeismicEvent revised = tacna(STORED_ID, 4.4, "II-III Tacna").revisedWith(tacna("2026-836", 4.6, "III Tacna"));

        assertThat(revised.getId()).isEqualTo(STORED_ID);
        assertThat(revised.getMagnitude()).isEqualTo(4.6);
        assertThat(revised.getIgpReport().orElseThrow().intensity()).isEqualTo("III Tacna");
    }

    @Test
    void anEventWithoutReportHasNoIgpCode() {
        assertThat(new SeismicEvent("IGP-1", 4.1, Instant.parse("2026-10-01T08:00:00Z"), -13.0, -76.0, 20.0)
                .getIgpCode()).isEmpty();
    }

    private static SeismicEvent tacna(String id, double magnitude, String intensity) {
        return new SeismicEvent(id, magnitude, "M", Instant.parse("2026-11-28T02:55:34Z"), -18.95, -70.52, 68.0,
                "108 km al S de Tacna, Tacna - Tacna",
                new IgpReport("2026-836", 836, "Intermedio", intensity, "OCEANO"));
    }
}
