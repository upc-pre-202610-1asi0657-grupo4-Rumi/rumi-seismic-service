package com.rumi.seismiccorrelation.infrastructure.external.igp;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/**
 * Fake IGP (rumi.igp.provider=fake, the default): answers with a real answer of the ArcGIS service saved
 * in igp/reported-events.json, so tests and demos run without internet and go through the same mapper.
 * With rumi.igp.fake.fail=true it fails like an unavailable IGP.
 */
@Component
@ConditionalOnProperty(name = "rumi.igp.provider", havingValue = "fake", matchIfMissing = true)
public class FixtureArcGisQueryOperation implements ArcGisQueryOperation {

    private final ObjectMapper objectMapper;
    private final Resource fixture;
    private final boolean fail;

    public FixtureArcGisQueryOperation(
            ObjectMapper objectMapper,
            @Value("${rumi.igp.fake.fixture:classpath:igp/reported-events.json}") Resource fixture,
            @Value("${rumi.igp.fake.fail:false}") boolean fail
    ) {
        this.objectMapper = objectMapper;
        this.fixture = fixture;
        this.fail = fail;
    }

    @Override
    public ArcGisQueryResponse query() {
        if (fail) {
            throw new IllegalStateException("Fake IGP configured to fail");
        }
        try (InputStream content = fixture.getInputStream()) {
            return objectMapper.readValue(content, ArcGisQueryResponse.class);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read the IGP fixture " + fixture, unreadable);
        }
    }
}
