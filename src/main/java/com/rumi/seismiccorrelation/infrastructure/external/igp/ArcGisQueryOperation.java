package com.rumi.seismiccorrelation.infrastructure.external.igp;

/**
 * Raw query of the reported events layer of the IGP. rumi.igp.provider selects the implementation:
 * fake (default, the real answer saved in igp/reported-events.json) or arcgis (the IGP over HTTP).
 */
@FunctionalInterface
public interface ArcGisQueryOperation {

    ArcGisQueryResponse query();
}
