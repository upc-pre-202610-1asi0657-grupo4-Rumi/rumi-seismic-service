package com.rumi.seismiccorrelation.infrastructure.external.igp;

/** The ArcGIS service of the IGP answered, but not with reported events. Counts as a failure of the circuit. */
public class ArcGisQueryException extends RuntimeException {

    public ArcGisQueryException(String message) {
        super(message);
    }

    public ArcGisQueryException(String message, Throwable cause) {
        super(message, cause);
    }
}
