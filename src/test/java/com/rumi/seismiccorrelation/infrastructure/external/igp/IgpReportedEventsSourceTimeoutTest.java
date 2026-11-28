package com.rumi.seismiccorrelation.infrastructure.external.igp;

import com.rumi.seismiccorrelation.domain.service.ReportedEventsSource;
import com.rumi.seismiccorrelation.domain.service.ReportedEventsUnavailableException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Same wiring as production with a short time limit, so the test does not wait 5 s. */
@SpringBootTest(
        classes = IgpReportedEventsSourceTimeoutTest.TestApplication.class,
        properties = {
                "resilience4j.timelimiter.instances.igpFeed.timeout-duration=200ms",
                "spring.autoconfigure.exclude="
                        + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration"
        }
)
class IgpReportedEventsSourceTimeoutTest {

    @Autowired
    private ReportedEventsSource source;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Test
    void aSlowIgpTimesOutAndCountsAsAFailure() {
        long start = System.nanoTime();

        assertThatThrownBy(source::fetchLatest)
                .isInstanceOf(ReportedEventsUnavailableException.class)
                .hasMessage("The IGP did not answer within the time limit");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        assertThat(circuitBreakerRegistry.circuitBreaker(IgpReportedEventsSource.IGP_FEED).getMetrics()
                .getNumberOfFailedCalls()).isEqualTo(1);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {

        @Bean
        IgpReportedEventsSource igpReportedEventsSource(TimeLimiterRegistry registry) {
            ArcGisQueryOperation slowQuery = () -> {
                try {
                    Thread.sleep(Duration.ofSeconds(3));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                return new ArcGisQueryResponse(List.of(), false, null);
            };
            return new IgpReportedEventsSource(slowQuery, new IgpReportedEventMapper(), registry);
        }
    }
}
