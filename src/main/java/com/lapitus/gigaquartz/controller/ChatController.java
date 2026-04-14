package com.lapitus.gigaquartz.controller;

import com.lapitus.gigaquartz.model.ChatRequest;
import com.lapitus.gigaquartz.scheduler.ScheduledJob;
import com.lapitus.gigaquartz.scheduler.SchedulerService;
import com.lapitus.gigaquartz.tools.ChatTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

@Controller
public class ChatController {

    private final ChatClient chatClient;
    private final SchedulerService schedulerService;

    public ChatController(ChatClient.Builder chatClientBuilder, ChatTools chatTools, SchedulerService schedulerService) {
        this.schedulerService = schedulerService;
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(10)
                .build();
        this.chatClient = chatClientBuilder
                .defaultSystem("""
                        Ты — полезный ассистент.
                        Когда пользователь просит выполнить задачу позже (например, "через 30 минут", "через 2 часа"), \
                        используй инструмент scheduleMessage.
                        После вызова scheduleMessage ОБЯЗАТЕЛЬНО включи в ответ ID задачи дословно, \
                        в формате: "Задача запланирована. ID: <id>".
                        Пользователь должен видеть точный ID, чтобы проверить статус задачи позже.
                        """)
                .defaultAdvisors(
                        MessageChatMemoryAdvisor.builder(chatMemory).build(),
                        new SimpleLoggerAdvisor())
                .defaultTools(chatTools)
                .build();
    }

    @GetMapping("/")
    public String index() {
        return "index";
    }

    @PostMapping(value = "/api/chat", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public Map<String, String> chat(@RequestBody ChatRequest req) {
        String reply = chatClient.prompt(req.message())
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, req.conversationId()))
                .call()
                .content();
        return Map.of("reply", reply);
    }

    @PostMapping(value = "/api/chat/stream", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ResponseBody
    public Flux<String> stream(@RequestBody ChatRequest req) {
        return chatClient.prompt(req.message())
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, req.conversationId()))
                .stream()
                .content();
    }

    @GetMapping(value = "/api/jobs", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<Map<String, String>> getAllJobs() {
        return schedulerService.getAllJobs().stream()
                .map(job -> Map.of(
                        "id", job.getId(),
                        "status", job.getStatus(),
                        "message", job.getMessage() != null ? job.getMessage() : "",
                        "scheduledAt", job.getScheduledAt().toString(),
                        "executedAt", job.getExecutedAt() != null ? job.getExecutedAt().toString() : "",
                        "result", job.getResult() != null ? job.getResult() : ""
                ))
                .toList();
    }

    @GetMapping(value = "/api/jobs/{jobId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<?> getJob(@PathVariable String jobId) {
        ScheduledJob job = schedulerService.getJob(jobId);
        if (job == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(Map.of(
                "id", job.getId(),
                "status", job.getStatus(),
                "message", job.getMessage(),
                "scheduledAt", job.getScheduledAt().toString(),
                "executedAt", job.getExecutedAt() != null ? job.getExecutedAt().toString() : "",
                "result", job.getResult() != null ? job.getResult() : ""
        ));
    }
}
