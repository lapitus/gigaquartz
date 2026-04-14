package com.lapitus.gigaquartz.tools;

import com.lapitus.gigaquartz.scheduler.ScheduledJob;
import com.lapitus.gigaquartz.scheduler.SchedulerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
public class ChatTools {

    private final SchedulerService schedulerService;

    @Tool(description = """
            Запланировать отправку сообщения в GigaChat через указанное количество секунд.
            Используй этот инструмент, когда пользователь просит выполнить задачу позже:
            'через 30 минут' = 1800 секунд, 'через 2 часа' = 7200 секунд, 'через 1 день' = 86400 секунд.
            Возвращает ID задачи, который пользователь может использовать для проверки статуса.
            """)
    public String scheduleMessage(
            @ToolParam(description = "Сообщение или задача для выполнения") String message,
            @ToolParam(description = "Через сколько секунд выполнить задачу") long delaySeconds,
            @ToolParam(description = "ID текущей беседы") String conversationId) {
        try {
            LocalDateTime runAt = LocalDateTime.now().plusSeconds(delaySeconds);
            String jobId = schedulerService.scheduleJob(message, conversationId, runAt);
            return String.format("Задача запланирована. ID задачи: %s. Выполнится через %d сек. (%s)",
                    jobId, delaySeconds, runAt);
        } catch (Exception e) {
            log.error("Ошибка при создании задачи", e);
            return "Ошибка создания задачи: " + e.getMessage();
        }
    }

    @Tool(description = "Показать список всех запланированных заданий с их статусом и описанием.")
    public String listJobs() {
        var jobs = schedulerService.getAllJobs();
        if (jobs.isEmpty()) {
            return "Запланированных заданий нет.";
        }
        StringBuilder sb = new StringBuilder("Все задания:\n\n");
        for (ScheduledJob job : jobs) {
            sb.append("ID: ").append(job.getId()).append("\n");
            sb.append("Статус: ").append(job.getStatus()).append("\n");
            sb.append("Сообщение: ").append(job.getMessage()).append("\n");
            sb.append("Запланировано на: ").append(job.getScheduledAt()).append("\n");
            if (job.getExecutedAt() != null) {
                sb.append("Выполнено в: ").append(job.getExecutedAt()).append("\n");
            }
            sb.append("---\n");
        }
        return sb.toString();
    }

    @Tool(description = "Получить статус и результат запланированного задания по его ID.")
    public String getJobStatus(
            @ToolParam(description = "ID задачи, полученный при планировании") String jobId) {
        ScheduledJob job = schedulerService.getJob(jobId);
        if (job == null) {
            return "Задача с ID " + jobId + " не найдена.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("ID: ").append(job.getId()).append("\n");
        sb.append("Статус: ").append(job.getStatus()).append("\n");
        sb.append("Запланировано на: ").append(job.getScheduledAt()).append("\n");
        if (job.getExecutedAt() != null) {
            sb.append("Выполнено в: ").append(job.getExecutedAt()).append("\n");
        }
        if (job.getResult() != null) {
            sb.append("Результат: ").append(job.getResult());
        }
        return sb.toString();
    }
}
