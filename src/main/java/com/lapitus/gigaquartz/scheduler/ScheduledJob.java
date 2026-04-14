package com.lapitus.gigaquartz.scheduler;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "scheduled_job")
@Getter
@Setter
public class ScheduledJob {

    @Id
    private String id;

    @Column(length = 2000)
    private String message;

    private String conversationId;

    private LocalDateTime scheduledAt;

    private LocalDateTime executedAt;

    /** PENDING | DONE | FAILED */
    private String status;

    @Column(length = 4000)
    private String result;
}
