package com.rumi.seismiccorrelation.infrastructure.external.igp;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;

/**
 * Queries the public ArcGIS REST service of the IGP (no API key): the latest maxRecords reported events
 * with a date and a code, newest first, only the fields Rumi maps and without geometry. Requests carry an
 * identifiable User-Agent and explicit connect and read timeouts.
 */
@Component
@ConditionalOnProperty(name = "rumi.igp.provider", havingValue = "arcgis")
public class HttpArcGisQueryOperation implements ArcGisQueryOperation {

    static final String WHERE = "fechaevento IS NOT NULL AND code IS NOT NULL";
    static final String OUT_FIELDS =
            "code,fechaevento,lat,lon,prof,ref,int_,magnitud,profundidad,departamento,reporte";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final URI queryUri;

    @Autowired
    public HttpArcGisQueryOperation(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${rumi.igp.reported-events-url}") String reportedEventsUrl,
            @Value("${rumi.igp.max-records:20}") int maxRecords,
            @Value("${rumi.igp.user-agent}") String userAgent,
            @Value("${rumi.igp.connect-timeout:3s}") Duration connectTimeout,
            @Value("${rumi.igp.read-timeout:5s}") Duration readTimeout
    ) {
        this(restClientBuilder.requestFactory(requestFactory(connectTimeout, readTimeout)), objectMapper,
                queryUri(reportedEventsUrl, maxRecords), userAgent);
    }

    HttpArcGisQueryOperation(RestClient.Builder restClientBuilder, ObjectMapper objectMapper, URI queryUri,
                             String userAgent) {
        this.restClient = restClientBuilder.defaultHeader(HttpHeaders.USER_AGENT, userAgent).build();
        this.objectMapper = objectMapper;
        this.queryUri = queryUri;
    }

    static URI queryUri(String reportedEventsUrl, int maxRecords) {
        return UriComponentsBuilder.fromUriString(reportedEventsUrl)
                .queryParam("where", WHERE)
                .queryParam("outFields", OUT_FIELDS)
                .queryParam("orderByFields", "fechaevento DESC")
                .queryParam("resultRecordCount", maxRecords)
                .queryParam("returnGeometry", false)
                .queryParam("f", "json")
                .encode()
                .build()
                .toUri();
    }

    private static SimpleClientHttpRequestFactory requestFactory(Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);
        return requestFactory;
    }

    /**
     * The body is read as bytes and parsed here, so the answer is decoded as UTF-8 (Junín, Áncash) whatever
     * content type ArcGIS declares.
     */
    @Override
    public ArcGisQueryResponse query() {
        byte[] body = restClient.get()
                .uri(queryUri)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(byte[].class);
        if (body == null || body.length == 0) {
            throw new ArcGisQueryException("The IGP answered without a body");
        }
        ArcGisQueryResponse response;
        try {
            response = objectMapper.readValue(body, ArcGisQueryResponse.class);
        } catch (IOException unreadable) {
            throw new ArcGisQueryException("The IGP answered with an unreadable body", unreadable);
        }
        if (response.error() != null) {
            throw new ArcGisQueryException("The IGP answered with ArcGIS error " + response.error().code());
        }
        return response;
    }
}
