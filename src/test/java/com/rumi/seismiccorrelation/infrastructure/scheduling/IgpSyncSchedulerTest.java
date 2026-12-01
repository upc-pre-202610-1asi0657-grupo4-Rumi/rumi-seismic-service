package com.rumi.seismiccorrelation.infrastructure.scheduling;

import com.rumi.seismiccorrelation.application.ReportedEventsSyncService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/** With polling on, the sync is scheduled with the configured simple durations ("60s", "1h"). */
@SpringBootTest(properties = {
        "rumi.igp.polling.enabled=true",
        "rumi.igp.initial-delay=1h",
        "rumi.igp.poll-interval=60s",
        "spring.rabbitmq.listener.simple.auto-startup=false"
})
@AutoConfigureTestDatabase
class IgpSyncSchedulerTest {

    @Autowired
    private IgpSyncScheduler scheduler;

    @Autowired
    private ScheduledTaskHolder scheduledTasks;

    @MockitoBean
    private ReportedEventsSyncService syncService;

    @Test
    void schedulesTheSync() {
        assertThat(scheduledTasks.getScheduledTasks())
                .anySatisfy(task -> assertThat(task.toString()).contains("syncReportedEvents"));
    }

    @Test
    void aFailingRunDoesNotStopTheNextOnes() {
        doThrow(new IllegalStateException("database down")).when(syncService).sync();

        scheduler.syncReportedEvents();

        verify(syncService).sync();
    }
}
