package com.rumi.seismiccorrelation;

import com.rumi.seismiccorrelation.domain.service.ReportedEventsSource;
import com.rumi.seismiccorrelation.infrastructure.scheduling.IgpSyncScheduler;
import com.rumi.seismiccorrelation.infrastructure.messaging.rabbitmq.SensorReadingRecordedSubscriber;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=false")
@AutoConfigureTestDatabase
class SeismicCorrelationServiceApplicationTest {

    @Autowired
    private SensorReadingRecordedSubscriber subscriber;

    @Autowired
    private ReportedEventsSource reportedEventsSource;

    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoadsWithoutABroker() {
        assertThat(subscriber).isNotNull();
        assertThat(reportedEventsSource.feed()).isEqualTo("IGP-CENSIS");
    }

    @Test
    void theTestsTurnThePollingOff() {
        assertThat(context.getBeansOfType(IgpSyncScheduler.class)).isEmpty();
    }
}
