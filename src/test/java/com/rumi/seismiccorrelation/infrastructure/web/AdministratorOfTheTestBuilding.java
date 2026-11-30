package com.rumi.seismiccorrelation.infrastructure.web;

import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Every request of the test carries the headers that rumi-api-gateway sets for the administrator of the sample
 * building (T11 rejects requests without them). The authorization itself is tested in SeismicAuthorizationTest.
 */
@TestConfiguration(proxyBeanMethods = false)
class AdministratorOfTheTestBuilding {

    @Bean
    MockMvcBuilderCustomizer gatewayHeaders() {
        return builder -> builder.defaultRequest(get("/")
                .header("X-User-Id", "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f")
                .header("X-Role", "ADMINISTRATOR")
                .header("X-Building-Id", OpenApiExamples.BUILDING_ID));
    }
}
