package com.rumi.seismiccorrelation.infrastructure.web;

/**
 * The request has no valid identity from the API gateway (401): no X-User-Id, or a malformed X-User-Id or
 * X-Building-Id. Through the gateway this never happens; it means the service was called directly.
 */
public class MissingGatewayIdentityException extends RuntimeException {

    public MissingGatewayIdentityException() {
        super("The request has no valid identity from the API gateway (X-User-Id). Call this endpoint through the "
                + "API gateway with a valid token.");
    }
}
