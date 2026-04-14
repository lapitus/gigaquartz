package com.lapitus.gigaquartz.scheduler;

import lombok.extern.slf4j.Slf4j;
import org.quartz.Job;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Slf4j
@Component
public class SendMessageJob implements Job {

    @Autowired
    private ChatClient.Builder chatClientBuilder;

    @Autowired
    private ScheduledJobRepository repository;

    @Override
    public void execute(JobExecutionContext context) throws JobExecutionException {
        JobDataMap data = context.getMergedJobDataMap();
        String jobId = data.getString("jobId");
        String message = data.getString("message");

        ScheduledJob job = repository.findById(jobId).orElse(null);
        if (job == null) {
            log.warn("Задача не найдена: {}", jobId);
            return;
        }

        log.info("Выполняю задачу {}: {}", jobId, message);
        try {
            String result = chatClientBuilder.build()
                    .prompt(message)
                    .call()
                    .content();
            job.setResult(result);
            job.setStatus("DONE");
        } catch (Exception e) {
            log.error("Задача {} завершилась с ошибкой", jobId, e);
            job.setStatus("FAILED");
            job.setResult(e.getMessage());
        }
        job.setExecutedAt(LocalDateTime.now());
        repository.save(job);
        log.info("Задача {} завершена со статусом {}", jobId, job.getStatus());
    }
}
