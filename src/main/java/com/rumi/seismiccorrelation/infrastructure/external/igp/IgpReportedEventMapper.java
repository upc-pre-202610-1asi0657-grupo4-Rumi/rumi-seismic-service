package com.rumi.seismiccorrelation.infrastructure.external.igp;

import com.rumi.seismiccorrelation.domain.model.IgpReport;
import com.rumi.seismiccorrelation.domain.model.SeismicEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Anti-corruption layer between the ArcGIS layer of the IGP and the domain: only this class knows the field
 * names of the IGP. A record without code, date, coordinates or magnitude, or with coordinates out of range,
 * is left out (the layer holds such records). Texts are cut to the length of their columns.
 */
@Component
public class IgpReportedEventMapper {

    static final int CODE_LENGTH = 20;
    static final int REFERENCE_LENGTH = 150;
    static final int DEPTH_CLASS_LENGTH = 20;
    static final int INTENSITY_LENGTH = 100;
    static final int REGION_LENGTH = 50;

    private static final Logger LOGGER = LoggerFactory.getLogger(IgpReportedEventMapper.class);

    /** The usable events of the answer, in the order of the answer; a repeated code is kept once. */
    public List<SeismicEvent> toDomain(ArcGisQueryResponse response) {
        List<ArcGisQueryResponse.Feature> features = Objects.requireNonNullElse(response.features(), List.of());
        List<SeismicEvent> events = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        for (ArcGisQueryResponse.Feature feature : features) {
            ArcGisQueryResponse.Attributes attributes = feature == null ? null : feature.attributes();
            if (isUsable(attributes) && codes.add(attributes.code().trim())) {
                events.add(toEvent(attributes));
            }
        }
        int discarded = features.size() - events.size();
        if (discarded > 0) {
            LOGGER.warn("Discarded {} of {} IGP records: incomplete, out of range or repeated",
                    discarded, features.size());
        }
        return events;
    }

    private static boolean isUsable(ArcGisQueryResponse.Attributes attributes) {
        return attributes != null
                && attributes.code() != null
                && !attributes.code().isBlank()
                && attributes.code().trim().length() <= CODE_LENGTH
                && attributes.fechaevento() != null
                && isBetween(attributes.lat(), -90, 90)
                && isBetween(attributes.lon(), -180, 180)
                && isBetween(attributes.magnitud(), 0, 10);
    }

    private static boolean isBetween(Double value, double min, double max) {
        return value != null && Double.isFinite(value) && value >= min && value <= max;
    }

    private static SeismicEvent toEvent(ArcGisQueryResponse.Attributes attributes) {
        String code = attributes.code().trim();
        Double depth = attributes.prof();
        return new SeismicEvent(
                code,
                attributes.magnitud(),
                SeismicEvent.IGP_MAGNITUDE_SCALE,
                Instant.ofEpochMilli(attributes.fechaevento()),
                attributes.lat(),
                attributes.lon(),
                depth == null || !Double.isFinite(depth) ? Double.NaN : depth,
                text(attributes.ref(), REFERENCE_LENGTH),
                new IgpReport(
                        code,
                        attributes.reporte(),
                        text(attributes.profundidad(), DEPTH_CLASS_LENGTH),
                        text(attributes.intensity(), INTENSITY_LENGTH),
                        text(attributes.departamento(), REGION_LENGTH)
                )
        );
    }

    /** Null for a missing or blank text, otherwise the trimmed text cut to maxLength. */
    private static String text(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
