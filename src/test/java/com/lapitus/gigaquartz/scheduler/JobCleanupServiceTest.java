package com.lapitus.gigaquartz.scheduler;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JobCleanupServiceTest {

    private final ScheduledJobRepository repository = mock(ScheduledJobRepository.class);
    private final JobCleanupService service = new JobCleanupService(repository);

    @Test
    void cleanupDeletesOldFinishedJobsWhenMaxAgeConfigured() {
        ReflectionTestUtils.setField(service, "maxAgeDays", 30);
        ReflectionTestUtils.setField(service, "maxRecords", 0);

        ScheduledJob oldJob = new ScheduledJob();
        oldJob.setId("old-1");
        when(repository.findOldFinishedJobs(any(LocalDateTime.class))).thenReturn(List.of(oldJob));
        when(repository.count()).thenReturn(0L);

        service.cleanup();

        ArgumentCaptor<List<ScheduledJob>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).deleteAll(captor.capture());
        assertThat(captor.getValue()).containsExactly(oldJob);
    }

    @Test
    void cleanupDeletesExcessFinishedJobsWhenRecordLimitExceeded() {
        ReflectionTestUtils.setField(service, "maxAgeDays", 0);
        ReflectionTestUtils.setField(service, "maxRecords", 2);

        ScheduledJob first = new ScheduledJob();
        first.setId("job-1");
        ScheduledJob second = new ScheduledJob();
        second.setId("job-2");
        ScheduledJob third = new ScheduledJob();
        third.setId("job-3");

        when(repository.count()).thenReturn(4L, 2L);
        when(repository.findOldFinishedJobs(any(LocalDateTime.class))).thenReturn(List.of(first, second, third));

        service.cleanup();

        ArgumentCaptor<List<ScheduledJob>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).deleteAll(captor.capture());
        assertThat(captor.getValue()).containsExactly(first, second);
    }

    @Test
    void cleanupDoesNothingWhenNothingMatchesLimits() {
        ReflectionTestUtils.setField(service, "maxAgeDays", 0);
        ReflectionTestUtils.setField(service, "maxRecords", 10);
        when(repository.count()).thenReturn(3L);

        service.cleanup();

        verify(repository, never()).deleteAll(any(Iterable.class));
    }
}
