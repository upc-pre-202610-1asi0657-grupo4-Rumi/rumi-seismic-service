package com.rumi.seismiccorrelation.domain.service;

import com.rumi.seismiccorrelation.domain.model.SeismicEvent;

import java.util.List;

/**
 * Port to the earthquakes recently reported by the IGP. Each event carries its IGP report (code included)
 * and the IGP code as its id until it is stored. Incomplete records of the source are already left out.
 */
public interface ReportedEventsSource {

    /** Name of the feed shown to the users, for example "IGP-CENSIS". */
    String feed();

    /**
     * The latest reported events, in any order.
     *
     * @throws ReportedEventsUnavailableException when the source fails, times out or its circuit is open
     */
    List<SeismicEvent> fetchLatest();
}
