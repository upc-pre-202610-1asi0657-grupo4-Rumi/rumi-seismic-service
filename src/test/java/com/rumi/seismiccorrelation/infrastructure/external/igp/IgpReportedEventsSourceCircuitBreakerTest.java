package com.rumi.seismiccorrelation.infrastructure.external.igp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rumi.seismiccorrelation.domain.service.ReportedEventsSource;
import com.rumi.seismiccorrelation.domain.service.ReportedEventsUnavailableException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The source as wired in production (circuit breaker igpFeed through Spring AOP) over a controllable query. */
@SpringBootTest(
        classes = IgpReportedEventsSourceCircuitBreakerTest.TestApplication.class,
        properties = {
                "spring.autoconfigure.exclude="
                        + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration,"
                        + "org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration"
        }
)
class IgpReportedEventsSourceCircuitBreakerTest {

    static final AtomicReference<ArcGisQueryOperation> QUERY = new AtomicReference<>();

    @Autowired
    private ReportedEventsSource source;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Autowired
    private TimeLimiterRegistry timeLimiterRegistry;

    private CircuitBreaker circuitBreaker;
    private final FixtureArcGisQueryOperation fixture = new FixtureArcGisQueryOperation(
            new ObjectMapper(), new ClassPathResource("igp/reported-events.json"), false);

    @BeforeEach
    void resetCircuit() {
        circuitBreaker = circuitBreakerRegistry.circuitBreaker(IgpReportedEventsSource.IGP_FEED);
        circuitBreaker.reset();
        QUERY.set(fixture);
    }

    @Test
    void usesTheDesignParameters() {
        CircuitBreakerConfig config = circuitBreaker.getCircuitBreakerConfig();

        assertThat(config.getFailureRateThreshold()).isEqualTo(50.0f);
        assertThat(config.getWaitIntervalFunctionInOpenState().apply(1)).isEqualTo(Duration.ofSeconds(60).toMillis());
        assertThat(timeLimiterRegistry.timeLimiter(IgpReportedEventsSource.IGP_FEED).getTimeLimiterConfig()
                .getTimeoutDuration()).isEqualTo(Duration.ofSeconds(5));
    }

    @Test
    void returnsTheMappedEventsWhenTheIgpAnswers() {
        assertThat(source.feed()).isEqualTo("IGP-CENSIS");
        assertThat(source.fetchLatest()).hasSize(20);
    }

    @Test
    void aFailingIgpIsReportedAsUnavailable() {
        QUERY.set(() -> {
            throw new ArcGisQueryException("The IGP answered with ArcGIS error 400");
        });

        assertThatThrownBy(source::fetchLatest)
                .isInstanceOf(ReportedEventsUnavailableException.class)
                .hasMessage("The IGP answered with ArcGIS error 400");
    }

    @Test
    void opensTheCircuitWhenHalfOfTheCallsFailAndStopsCallingTheIgp() {
        AtomicInteger calls = new AtomicInteger();
        QUERY.set(() -> {
            calls.incrementAndGet();
            throw new IllegalStateException("IGP service unavailable");
        });

        assertThatThrownBy(source::fetchLatest).isInstanceOf(ReportedEventsUnavailableException.class);
        assertThatThrownBy(source::fetchLatest).isInstanceOf(ReportedEventsUnavailableException.class);

        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThatThrownBy(source::fetchLatest)
                .isInstanceOf(ReportedEventsUnavailableException.class)
                .hasMessage("Circuit open: the IGP is not called for now");
        assertThat(calls).hasValue(2);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {

        @Bean
        IgpReportedEventMapper igpReportedEventMapper() {
            return new IgpReportedEventMapper();
        }

        @Bean
        IgpReportedEventsSource igpReportedEventsSource(IgpReportedEventMapper mapper, TimeLimiterRegistry registry) {
            return new IgpReportedEventsSource(() -> QUERY.get().query(), mapper, registry);
        }
    }
}
