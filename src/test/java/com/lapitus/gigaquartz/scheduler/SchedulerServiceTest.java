package com.lapitus.gigaquartz.scheduler;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.quartz.JobDetail;
import org.quartz.Scheduler;
import org.quartz.Trigger;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SchedulerServiceTest {

    private final Scheduler scheduler = mock(Scheduler.class);
    private final ScheduledJobRepository repository = mock(ScheduledJobRepository.class);
    private final SchedulerService service = new SchedulerService(scheduler, repository);

    @Test
    void scheduleJobPersistsEntityAndRegistersQuartzJob() throws Exception {
        LocalDateTime runAt = LocalDateTime.of(2026, 4, 18, 15, 30);

        String jobId = service.scheduleJob("Напомни о звонке", "conv-1", runAt);

        ArgumentCaptor<ScheduledJob> entityCaptor = ArgumentCaptor.forClass(ScheduledJob.class);
        verify(repository).save(entityCaptor.capture());
        ScheduledJob saved = entityCaptor.getValue();

        assertThat(saved.getId()).isEqualTo(jobId);
        assertThat(saved.getMessage()).isEqualTo("Напомни о звонке");
        assertThat(saved.getConversationId()).isEqualTo("conv-1");
        assertThat(saved.getScheduledAt()).isEqualTo(runAt);
        assertThat(saved.getStatus()).isEqualTo("PENDING");

        ArgumentCaptor<JobDetail> jobCaptor = ArgumentCaptor.forClass(JobDetail.class);
        ArgumentCaptor<Trigger> triggerCaptor = ArgumentCaptor.forClass(Trigger.class);
        verify(scheduler).scheduleJob(jobCaptor.capture(), triggerCaptor.capture());

        JobDetail jobDetail = jobCaptor.getValue();
        Trigger trigger = triggerCaptor.getValue();

        assertThat(jobDetail.getJobClass()).isEqualTo(SendMessageJob.class);
        assertThat(jobDetail.getKey().getName()).isEqualTo(jobId);
        assertThat(jobDetail.getJobDataMap().getString("jobId")).isEqualTo(jobId);
        assertThat(jobDetail.getJobDataMap().getString("message")).isEqualTo("Напомни о звонке");
        assertThat(jobDetail.getJobDataMap().getString("conversationId")).isEqualTo("conv-1");
        assertThat(trigger.getJobKey()).isEqualTo(jobDetail.getKey());
    }

    @Test
    void getJobReturnsEntityFromRepository() {
        ScheduledJob job = new ScheduledJob();
        job.setId("job-1");
        when(repository.findById("job-1")).thenReturn(Optional.of(job));

        ScheduledJob result = service.getJob("job-1");

        assertThat(result).isSameAs(job);
    }

    @Test
    void getAllJobsDelegatesToRepository() {
        ScheduledJob first = new ScheduledJob();
        ScheduledJob second = new ScheduledJob();
        when(repository.findAll()).thenReturn(List.of(first, second));

        List<ScheduledJob> jobs = service.getAllJobs();

        assertThat(jobs).containsExactly(first, second);
    }
}
