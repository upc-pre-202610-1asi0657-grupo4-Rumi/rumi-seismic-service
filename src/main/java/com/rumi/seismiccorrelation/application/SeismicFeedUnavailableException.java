package com.rumi.seismiccorrelation.application;

/** No seismic event is stored yet: the IGP has not been read successfully since the database was created. */
public class SeismicFeedUnavailableException extends RuntimeException {

    public SeismicFeedUnavailableException() {
        super("No seismic event reported by the IGP is stored yet");
    }
}
