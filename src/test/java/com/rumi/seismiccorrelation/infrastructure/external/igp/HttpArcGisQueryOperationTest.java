package com.rumi.seismiccorrelation.infrastructure.external.igp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpArcGisQueryOperationTest {

    static final String URL = "https://igp.test/arcgis/rest/services/monitoreocensis/SismosReportados/MapServer/0/query";
    static final String USER_AGENT = "Rumi-Seismic/1.0 (test)";
    static final String ONE_EVENT = """
            {"features":[{"attributes":{"code":"2026-835","fechaevento":1795662981000,"lat":-12.23,"lon":-75.35,
            "prof":10,"ref":"20 km al S de Chupaca, Chupaca - Junín","int_":"II-III Chupaca","magnitud":3.4,
            "profundidad":"Superficial","departamento":"JUNÍN","reporte":835}}],"exceededTransferLimit":true}""";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final HttpArcGisQueryOperation operation = new HttpArcGisQueryOperation(
            builder, new ObjectMapper(), HttpArcGisQueryOperation.queryUri(URL, 20), USER_AGENT);

    @Test
    void asksOnlyForTheLatestDatedEventsWithTheMappedFieldsAndAnIdentifiableUserAgent() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(URL)))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.USER_AGENT, USER_AGENT))
                .andExpect(queryParam("where", "fechaevento%20IS%20NOT%20NULL%20AND%20code%20IS%20NOT%20NULL"))
                .andExpect(queryParam("outFields",
                        "code,fechaevento,lat,lon,prof,ref,int_,magnitud,profundidad,departamento,reporte"))
                .andExpect(queryParam("orderByFields", "fechaevento%20DESC"))
                .andExpect(queryParam("resultRecordCount", "20"))
                .andExpect(queryParam("returnGeometry", "false"))
                .andExpect(queryParam("f", "json"))
                .andRespond(withSuccess(ONE_EVENT.getBytes(StandardCharsets.UTF_8), MediaType.APPLICATION_JSON));

        ArcGisQueryResponse response = operation.query();

        assertThat(response.features()).hasSize(1);
        assertThat(response.features().getFirst().attributes().ref()).endsWith("Junín");
        assertThat(response.features().getFirst().attributes().intensity()).isEqualTo("II-III Chupaca");
        server.verify();
    }

    @Test
    void decodesTheBodyAsUtf8WhateverTheDeclaredContentType() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(URL)))
                .andRespond(withSuccess(ONE_EVENT.getBytes(StandardCharsets.UTF_8), MediaType.TEXT_PLAIN));

        assertThat(operation.query().features().getFirst().attributes().departamento()).isEqualTo("JUNÍN");
    }

    @Test
    void anArcGisErrorAnsweredWith200IsAFailure() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(URL)))
                .andRespond(withSuccess("{\"error\":{\"code\":400,\"message\":\"Failed to execute query.\"}}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(operation::query)
                .isInstanceOf(ArcGisQueryException.class)
                .hasMessage("The IGP answered with ArcGIS error 400");
    }

    @Test
    void anUnreadableBodyIsAFailure() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(URL)))
                .andRespond(withSuccess("<html>maintenance</html>", MediaType.TEXT_HTML));

        assertThatThrownBy(operation::query).isInstanceOf(ArcGisQueryException.class);
    }

    @Test
    void aServerErrorIsAFailure() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(URL))).andRespond(withServerError());

        assertThatThrownBy(operation::query).isInstanceOf(RuntimeException.class);
    }

    @Test
    void aSlowIgpHitsTheReadTimeout() throws Exception {
        HttpServer slowIgp = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        slowIgp.createContext("/", exchange -> {
            try {
                Thread.sleep(Duration.ofSeconds(3));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        slowIgp.start();
        try {
            String url = "http://127.0.0.1:" + slowIgp.getAddress().getPort() + "/query";
            HttpArcGisQueryOperation slow = new HttpArcGisQueryOperation(RestClient.builder(), new ObjectMapper(),
                    url, 20, USER_AGENT, Duration.ofSeconds(1), Duration.ofMillis(300));
            long start = System.nanoTime();

            assertThatThrownBy(slow::query).isInstanceOf(ResourceAccessException.class);
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        } finally {
            slowIgp.stop(0);
        }
    }

    @Test
    void buildsTheQueryOnTheConfiguredUrl() {
        URI uri = HttpArcGisQueryOperation.queryUri(URL, 5);

        assertThat(uri.toString()).startsWith(URL + "?where=").contains("resultRecordCount=5");
    }
}
