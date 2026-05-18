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
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

@Controller
public class ChatController {

    private final ChatClient chatClient;
    private final SchedulerService schedulerService;
    private final List<ToolCallbackProvider> toolCallbackProviders;

    public ChatController(ChatClient.Builder chatClientBuilder,
                          ChatTools chatTools,
                          ObjectProvider<ToolCallbackProvider> toolCallbackProvider,
                          SchedulerService schedulerService) {
        this.schedulerService = schedulerService;
        this.toolCallbackProviders = toolCallbackProvider.orderedStream()
                .toList();
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(10)
                .build();
        ChatClient.Builder builder = chatClientBuilder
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
                .defaultTools(chatTools);

        this.toolCallbackProviders.forEach(builder::defaultToolCallbacks);

        this.chatClient = builder.build();
    }

    @GetMapping(value = "/api/mcp/tools", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<Map<String, Object>> getMcpTools() {
        return toolCallbackProviders.stream()
                .map(provider -> Map.<String, Object>of(
                        "provider", provider.getClass().getName(),
                        "tools", List.of(provider.getToolCallbacks()).stream()
                                .map(tool -> {
                                    var definition = tool.getToolDefinition();
                                    return Map.of(
                                            "name", definition.name(),
                                            "description", definition.description(),
                                            "inputSchema", definition.inputSchema()
                                    );
                                })
                                .toList()
                ))
                .toList();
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
        return Mono.fromSupplier(() -> chatClient.prompt(req.message())
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, req.conversationId()))
                .call()
                .content())
                .flux();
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
