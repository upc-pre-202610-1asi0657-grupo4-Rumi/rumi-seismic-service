package com.rumi.seismiccorrelation.infrastructure.web;

/**
 * The signed-in user may not read this (403): the building is not in its token, or its role does not allow it.
 */
public class SeismicAccessDeniedException extends RuntimeException {

    public SeismicAccessDeniedException(String message) {
        super(message);
    }
}
