package com.rumi.seismiccorrelation.infrastructure.external.igp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Answer of the ArcGIS REST query of the IGP layer monitoreocensis/SismosReportados (f=json), with only the
 * fields Rumi asks for. Every attribute may be null: the layer holds records without date or coordinates.
 * exceededTransferLimit only says that the layer has more records than the ones asked for. ArcGIS answers
 * some failures with HTTP 200 and an error object instead of features.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ArcGisQueryResponse(List<Feature> features, Boolean exceededTransferLimit, Error error) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Feature(Attributes attributes) {
    }

    /**
     * @param code         IGP code, for example "2026-836"
     * @param fechaevento  occurrence time in epoch milliseconds (UTC)
     * @param prof         depth in km
     * @param ref          reference of the epicenter
     * @param intensity    Mercalli intensity as text (field int_)
     * @param magnitud     magnitude; the string field mag is not used
     * @param profundidad  depth class: Superficial, Intermedio or Profundo
     * @param departamento department of the epicenter, OCEANO at sea
     * @param reporte      number of the report in its year
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Attributes(
            String code,
            Long fechaevento,
            Double lat,
            Double lon,
            Double prof,
            String ref,
            @JsonProperty("int_") String intensity,
            Double magnitud,
            String profundidad,
            String departamento,
            Integer reporte
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Error(Integer code, String message) {
    }
}
