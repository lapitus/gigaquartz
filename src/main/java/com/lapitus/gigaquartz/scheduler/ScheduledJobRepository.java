package com.lapitus.gigaquartz.scheduler;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ScheduledJobRepository extends JpaRepository<ScheduledJob, String> {

    /** Завершённые задачи старше указанного времени */
    @Query("SELECT j FROM ScheduledJob j WHERE j.status IN ('DONE', 'FAILED') AND j.scheduledAt < :before ORDER BY j.scheduledAt ASC")
    List<ScheduledJob> findOldFinishedJobs(LocalDateTime before);

    /** Количество всех записей */
    long count();
}
