package com.rumi.seismiccorrelation.domain.event;

/**
 * Announces the earthquakes stored or revised by the IGP sync. Best effort: a failure is logged and never stops the
 * sync; the next stored report, or the next start of the service, announces the latest earthquake again.
 */
public interface SeismicEventReportedPublisher {

    void publish(SeismicEventReported event);
}
