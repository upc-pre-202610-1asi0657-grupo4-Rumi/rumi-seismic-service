package com.rumi.seismiccorrelation.infrastructure.external.igp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rumi.seismiccorrelation.domain.model.IgpReport;
import com.rumi.seismiccorrelation.domain.model.SeismicEvent;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IgpReportedEventMapperTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final IgpReportedEventMapper mapper = new IgpReportedEventMapper();

    @Test
    void mapsTheRealAnswerOfTheIgp() throws IOException {
        ArcGisQueryResponse response = read("igp/reported-events.json");

        List<SeismicEvent> events = mapper.toDomain(response);

        assertThat(response.exceededTransferLimit()).isTrue();
        assertThat(events).hasSize(20);
        SeismicEvent tacna = events.stream()
                .filter(event -> event.getIgpCode().orElseThrow().equals("2026-836"))
                .findFirst()
                .orElseThrow();
        assertThat(tacna.getId()).isEqualTo("2026-836");
        // 1795834534000 ms = 2026-11-27 21:55:34 in Lima (UTC-5)
        assertThat(tacna.getOccurredAt()).isEqualTo(Instant.parse("2026-11-28T02:55:34Z"));
        assertThat(tacna.getMagnitude()).isEqualTo(4.4);
        assertThat(tacna.getMagnitudeScale()).isEqualTo("M");
        assertThat(tacna.getLatitude()).isEqualTo(-18.95);
        assertThat(tacna.getLongitude()).isEqualTo(-70.52);
        assertThat(tacna.getDepth()).isEqualTo(68.0);
        assertThat(tacna.getEpicenterDescription()).isEqualTo("108 km al S de Tacna, Tacna - Tacna");
        assertThat(tacna.getSource()).isEqualTo("IGP");
        assertThat(tacna.getIgpReport()).contains(
                new IgpReport("2026-836", 836, "Intermedio", "II-III Tacna", "OCEANO"));
    }

    @Test
    void keepsTheAccentsOfTheRealAnswer() throws IOException {
        List<SeismicEvent> events = mapper.toDomain(read("igp/reported-events.json"));

        assertThat(events).anySatisfy(event -> {
            assertThat(event.getIgpCode()).contains("2026-835");
            assertThat(event.getEpicenterDescription()).isEqualTo("20 km al S de Chupaca, Chupaca - Junín");
            assertThat(event.getIgpReport().orElseThrow().region()).isEqualTo("JUNÍN");
        });
    }

    @Test
    void anEmptyIntensityBecomesNull() throws IOException {
        List<SeismicEvent> events = mapper.toDomain(read("igp/reported-events.json"));

        assertThat(events).anySatisfy(event -> {
            assertThat(event.getIgpCode()).contains("2026-832");
            assertThat(event.getIgpReport().orElseThrow().intensity()).isNull();
        });
    }

    @Test
    void leavesOutRecordsWithoutCodeDateCoordinatesOrMagnitude() throws IOException {
        List<SeismicEvent> events = mapper.toDomain(read("igp/incomplete-records.json"));

        assertThat(events).extracting(event -> event.getIgpCode().orElseThrow())
                .containsExactly("2026-838", "2026-832");
    }

    @Test
    void keepsARepeatedCodeOnce() {
        ArcGisQueryResponse.Attributes record = new ArcGisQueryResponse.Attributes(
                "2026-838", 1795887944000L, -7.28, -81.01, 24.0, "Pimentel", "III", 4.5, "Superficial", "OCEANO", 838);
        ArcGisQueryResponse response = new ArcGisQueryResponse(List.of(
                new ArcGisQueryResponse.Feature(record), new ArcGisQueryResponse.Feature(record)), false, null);

        assertThat(mapper.toDomain(response)).hasSize(1);
    }

    @Test
    void anAnswerWithoutFeaturesHasNoEvents() {
        assertThat(mapper.toDomain(new ArcGisQueryResponse(null, null, null))).isEmpty();
    }

    @Test
    void cutsLongTextsToTheirColumns() {
        String longReference = "x".repeat(400);
        ArcGisQueryResponse response = new ArcGisQueryResponse(List.of(new ArcGisQueryResponse.Feature(
                new ArcGisQueryResponse.Attributes("2026-1", 1795887944000L, -7.28, -81.01, null, longReference,
                        null, 4.5, null, null, null))), false, null);

        SeismicEvent event = mapper.toDomain(response).getFirst();

        assertThat(event.getEpicenterDescription()).hasSize(IgpReportedEventMapper.REFERENCE_LENGTH);
        assertThat(event.getDepth()).isNaN();
    }

    private ArcGisQueryResponse read(String path) throws IOException {
        try (InputStream content = getClass().getClassLoader().getResourceAsStream(path)) {
            return objectMapper.readValue(content, ArcGisQueryResponse.class);
        }
    }
}
