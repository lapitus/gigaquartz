package com.lapitus.gigaquartz.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobCleanupService {

    private final ScheduledJobRepository repository;

    /** Максимальный возраст завершённых задач в днях (0 = не чистить по возрасту) */
    @Value("${gigaquartz.cleanup.max-age-days:30}")
    private int maxAgeDays;

    /** Максимальное количество записей в таблице (0 = не ограничивать) */
    @Value("${gigaquartz.cleanup.max-records:1000}")
    private int maxRecords;

    /** Запускается каждый час */
    @Scheduled(fixedRateString = "${gigaquartz.cleanup.interval-ms:3600000}")
    @Transactional
    public void cleanup() {
        int deleted = 0;

        // 1. Удаляем старые завершённые задачи по возрасту
        if (maxAgeDays > 0) {
            LocalDateTime threshold = LocalDateTime.now().minusDays(maxAgeDays);
            List<ScheduledJob> old = repository.findOldFinishedJobs(threshold);
            if (!old.isEmpty()) {
                repository.deleteAll(old);
                deleted += old.size();
            }
        }

        // 2. Если всё ещё превышен лимит записей — удаляем самые старые завершённые
        if (maxRecords > 0) {
            long total = repository.count();
            if (total > maxRecords) {
                long toDelete = total - maxRecords;
                List<ScheduledJob> excess = repository.findOldFinishedJobs(LocalDateTime.now());
                List<ScheduledJob> candidates = excess.stream()
                        .limit(toDelete)
                        .toList();
                if (!candidates.isEmpty()) {
                    repository.deleteAll(candidates);
                    deleted += candidates.size();
                }
            }
        }

        if (deleted > 0) {
            log.info("Очистка БД: удалено {} записей. Осталось: {}", deleted, repository.count());
        }
    }
}
