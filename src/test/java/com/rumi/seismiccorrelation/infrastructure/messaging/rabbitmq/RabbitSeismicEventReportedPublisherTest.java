package com.rumi.seismiccorrelation.infrastructure.messaging.rabbitmq;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.rumi.seismiccorrelation.domain.event.SeismicEventReported;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.net.ConnectException;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * The contract of SeismicEventReported is the JSON only: Notification reads these field names.
 */
class RabbitSeismicEventReportedPublisherTest {

    private static final SeismicEventReported EVENT = new SeismicEventReported(
            UUID.fromString("1f0c3a2b-4d5e-4f60-8a7b-9c0d1e2f3a4b"), "2026-836", 4.4,
            "108 km al S de Tacna, Tacna - Tacna", -18.98, -70.31, null,
            Instant.parse("2026-11-28T02:55:34Z"), Instant.parse("2026-11-28T02:57:00Z"));

    private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final RabbitSeismicEventReportedPublisher publisher =
            new RabbitSeismicEventReportedPublisher(rabbitTemplate, objectMapper);

    @Test
    void publishesPlainJsonWithTheReportedRoutingKey() throws Exception {
        publisher.publish(EVENT);

        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);
        verify(rabbitTemplate).send(eq("rumi.seismic-correlation.events"), eq("seismic-correlation.event.reported"),
                message.capture());
        JsonNode json = objectMapper.readTree(message.getValue().getBody());
        assertThat(json.get("eventId").asText()).isEqualTo("1f0c3a2b-4d5e-4f60-8a7b-9c0d1e2f3a4b");
        assertThat(json.get("igpCode").asText()).isEqualTo("2026-836");
        assertThat(json.get("magnitude").asDouble()).isEqualTo(4.4);
        assertThat(json.get("reference").asText()).isEqualTo("108 km al S de Tacna, Tacna - Tacna");
        assertThat(json.get("depthKm").isNull()).isTrue();
        assertThat(json.get("occurredAt").asText()).isEqualTo("2026-11-28T02:55:34Z");
        assertThat(message.getValue().getMessageProperties().getHeaders()).doesNotContainKey("__TypeId__");
        assertThat(message.getValue().getMessageProperties().getMessageId()).isEqualTo(EVENT.eventId().toString());
    }

    @Test
    void aBrokerThatIsDownDoesNotStopTheCaller() {
        doThrow(new AmqpConnectException(new ConnectException("refused")))
                .when(rabbitTemplate).send(anyString(), anyString(), any(Message.class));

        assertThatCode(() -> publisher.publish(EVENT)).doesNotThrowAnyException();
    }
}
