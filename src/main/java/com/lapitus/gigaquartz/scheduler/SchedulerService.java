package com.lapitus.gigaquartz.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.*;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SchedulerService {

    private final Scheduler scheduler;
    private final ScheduledJobRepository repository;

    public String scheduleJob(String message, String conversationId, LocalDateTime runAt) throws SchedulerException {
        String jobId = UUID.randomUUID().toString();

        ScheduledJob entity = new ScheduledJob();
        entity.setId(jobId);
        entity.setMessage(message);
        entity.setConversationId(conversationId);
        entity.setScheduledAt(runAt);
        entity.setStatus("PENDING");
        repository.save(entity);

        JobDetail jobDetail = JobBuilder.newJob(SendMessageJob.class)
                .withIdentity(jobId)
                .usingJobData("jobId", jobId)
                .usingJobData("message", message)
                .usingJobData("conversationId", conversationId)
                .storeDurably()
                .build();

        Trigger trigger = TriggerBuilder.newTrigger()
                .forJob(jobDetail)
                .withIdentity("trigger-" + jobId)
                .startAt(Date.from(runAt.atZone(ZoneId.systemDefault()).toInstant()))
                .build();

        scheduler.scheduleJob(jobDetail, trigger);
        log.info("Задача {} запланирована на {}", jobId, runAt);
        return jobId;
    }

    public ScheduledJob getJob(String jobId) {
        return repository.findById(jobId).orElse(null);
    }

    public List<ScheduledJob> getAllJobs() {
        return repository.findAll();
    }
}
