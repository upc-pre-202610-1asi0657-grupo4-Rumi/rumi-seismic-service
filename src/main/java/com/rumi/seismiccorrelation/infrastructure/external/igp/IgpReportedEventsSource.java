package com.rumi.seismiccorrelation.infrastructure.external.igp;

import com.rumi.seismiccorrelation.domain.model.SeismicEvent;
import com.rumi.seismiccorrelation.domain.service.ReportedEventsSource;
import com.rumi.seismiccorrelation.domain.service.ReportedEventsUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;

/**
 * Reported events of the IGP (CENSIS) behind the circuit breaker and time limiter igpFeed (QA-05): a call
 * that fails or takes longer than the time limit counts as a failure, and while the circuit is open the
 * IGP is not called. Every failure reaches the caller as ReportedEventsUnavailableException.
 */
@Component
public class IgpReportedEventsSource implements ReportedEventsSource {

    public static final String FEED = "IGP-CENSIS";
    static final String IGP_FEED = "igpFeed";

    private final ArcGisQueryOperation queryOperation;
    private final IgpReportedEventMapper mapper;
    private final TimeLimiter timeLimiter;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public IgpReportedEventsSource(
            ArcGisQueryOperation queryOperation,
            IgpReportedEventMapper mapper,
            TimeLimiterRegistry timeLimiterRegistry
    ) {
        this.queryOperation = queryOperation;
        this.mapper = mapper;
        this.timeLimiter = timeLimiterRegistry.timeLimiter(IGP_FEED);
    }

    @Override
    public String feed() {
        return FEED;
    }

    @Override
    @CircuitBreaker(name = IGP_FEED, fallbackMethod = "unavailable")
    public List<SeismicEvent> fetchLatest() {
        return mapper.toDomain(queryWithinTimeLimit());
    }

    public List<SeismicEvent> unavailable(Throwable failure) {
        throw new ReportedEventsUnavailableException(describe(failure), failure);
    }

    private ArcGisQueryResponse queryWithinTimeLimit() {
        try {
            return timeLimiter.executeFutureSupplier(() -> executor.submit(queryOperation::query));
        } catch (RuntimeException failure) {
            throw failure;
        } catch (TimeoutException slow) {
            throw new ArcGisQueryException("The IGP did not answer within the time limit", slow);
        } catch (Exception failure) {
            throw new ArcGisQueryException("IGP query failed: " + failure.getClass().getSimpleName(), failure);
        }
    }

    /** A short reason without URLs or bodies, kept in the sync status. */
    private static String describe(Throwable failure) {
        if (failure instanceof CallNotPermittedException) {
            return "Circuit open: the IGP is not called for now";
        }
        if (failure instanceof ArcGisQueryException) {
            return failure.getMessage();
        }
        return "IGP query failed: " + failure.getClass().getSimpleName();
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
