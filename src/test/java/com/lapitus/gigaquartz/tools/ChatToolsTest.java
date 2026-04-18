package com.lapitus.gigaquartz.tools;

import com.lapitus.gigaquartz.scheduler.ScheduledJob;
import com.lapitus.gigaquartz.scheduler.SchedulerService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChatToolsTest {

    private final SchedulerService schedulerService = mock(SchedulerService.class);
    private final ChatTools chatTools = new ChatTools(schedulerService);

    @Test
    void scheduleMessageReturnsJobIdWhenSchedulingSucceeds() throws Exception {
        when(schedulerService.scheduleJob(eq("Напомни про встречу"), eq("conv-1"), any(LocalDateTime.class)))
                .thenReturn("job-123");

        String result = chatTools.scheduleMessage("Напомни про встречу", 120, "conv-1");

        assertThat(result)
                .contains("job-123")
                .contains("120");
    }

    @Test
    void scheduleMessageReturnsErrorMessageWhenSchedulingFails() throws Exception {
        when(schedulerService.scheduleJob(eq("Напомни про встречу"), eq("conv-1"), any(LocalDateTime.class)))
                .thenThrow(new RuntimeException("scheduler down"));

        String result = chatTools.scheduleMessage("Напомни про встречу", 120, "conv-1");

        assertThat(result).contains("scheduler down");
    }

    @Test
    void listJobsReturnsEmptyMessageWhenNoJobsExist() {
        when(schedulerService.getAllJobs()).thenReturn(List.of());

        String result = chatTools.listJobs();

        assertThat(result).contains("нет");
    }

    @Test
    void listJobsReturnsFormattedJobsWhenJobsExist() {
        ScheduledJob job = new ScheduledJob();
        job.setId("job-1");
        job.setStatus("DONE");
        job.setMessage("Сделать отчёт");
        job.setScheduledAt(LocalDateTime.of(2026, 4, 18, 10, 0));
        job.setExecutedAt(LocalDateTime.of(2026, 4, 18, 10, 5));

        when(schedulerService.getAllJobs()).thenReturn(List.of(job));

        String result = chatTools.listJobs();

        assertThat(result)
                .contains("job-1")
                .contains("DONE")
                .contains("Сделать отчёт");
    }

    @Test
    void getJobStatusReturnsNotFoundMessageForUnknownJob() {
        when(schedulerService.getJob("missing")).thenReturn(null);

        String result = chatTools.getJobStatus("missing");

        assertThat(result).contains("missing").contains("не найдена");
    }

    @Test
    void getJobStatusReturnsFormattedJobDetails() {
        ScheduledJob job = new ScheduledJob();
        job.setId("job-2");
        job.setStatus("DONE");
        job.setScheduledAt(LocalDateTime.of(2026, 4, 18, 12, 0));
        job.setExecutedAt(LocalDateTime.of(2026, 4, 18, 12, 1));
        job.setResult("Готово");

        when(schedulerService.getJob("job-2")).thenReturn(job);

        String result = chatTools.getJobStatus("job-2");

        assertThat(result)
                .contains("job-2")
                .contains("DONE")
                .contains("Готово");
    }
}
