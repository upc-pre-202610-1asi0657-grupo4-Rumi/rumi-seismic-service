package com.rumi.seismiccorrelation.domain.model;

import java.util.Objects;

/**
 * What the IGP says about an event besides its time, magnitude and epicenter.
 *
 * @param code         IGP code of the report, for example "2026-836"; unique per event
 * @param reportNumber number of the report in its year (836), optional
 * @param depthClass   "Superficial", "Intermedio" or "Profundo", optional
 * @param intensity    Modified Mercalli intensity as text, for example "II-III Tacna", optional
 * @param region       department of the epicenter, "OCEANO" at sea, optional
 */
public record IgpReport(String code, Integer reportNumber, String depthClass, String intensity, String region) {

    public IgpReport {
        Objects.requireNonNull(code, "IGP code is required");
        if (code.isBlank()) {
            throw new IllegalArgumentException("IGP code must not be blank");
        }
    }

    public static IgpReport ofCode(String code) {
        return new IgpReport(code, null, null, null, null);
    }
}
