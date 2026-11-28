package com.rumi.seismiccorrelation.domain.service;

/** The source of reported events could not be read (failure, timeout or open circuit). */
public class ReportedEventsUnavailableException extends RuntimeException {

    public ReportedEventsUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
