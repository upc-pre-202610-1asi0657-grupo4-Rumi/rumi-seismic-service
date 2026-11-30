package com.rumi.seismiccorrelation.infrastructure.messaging.rabbitmq;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rumi.seismiccorrelation.domain.event.SeismicEventReported;
import com.rumi.seismiccorrelation.domain.event.SeismicEventReportedPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Publishes SeismicEventReported as plain JSON (no Java type headers) on rumi.seismic-correlation.events with routing
 * key seismic-correlation.event.reported. A broker that is down is logged, never thrown: the sync goes on.
 */
@Component
public class RabbitSeismicEventReportedPublisher implements SeismicEventReportedPublisher {

    private static final Logger LOGGER = LoggerFactory.getLogger(RabbitSeismicEventReportedPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public RabbitSeismicEventReportedPublisher(RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void publish(SeismicEventReported event) {
        try {
            MessageProperties properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setContentEncoding(StandardCharsets.UTF_8.name());
            properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            properties.setMessageId(event.eventId().toString());
            properties.setType("SeismicEventReported");
            byte[] body = objectMapper.writeValueAsBytes(event);
            rabbitTemplate.send(SeismicCorrelationMessagingConfiguration.CORRELATED_EVENT_EXCHANGE,
                    SeismicCorrelationMessagingConfiguration.REPORTED_EVENT_ROUTING_KEY, new Message(body, properties));
        } catch (AmqpException | JsonProcessingException failure) {
            LOGGER.warn("SeismicEventReported {} for IGP report {} was not published: {}", event.eventId(),
                    event.igpCode(), failure.getClass().getSimpleName());
        }
    }
}
