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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Controller
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);
    private static final ToolCallback[] EMPTY_CALLBACKS = new ToolCallback[0];

    private final ChatClient chatClient;
    private final ChatTools chatTools;
    private final SchedulerService schedulerService;
    private final ToolCallbackProvider mcpToolProvider;

    /** Кеш инструментов MCP — снимается при старте, обновляется через /api/mcp/refresh. */
    private volatile ToolCallback[] mcpToolsCache = EMPTY_CALLBACKS;

    public ChatController(ChatClient.Builder chatClientBuilder,
                          ChatTools chatTools,
                          SchedulerService schedulerService,
                          @Autowired ToolCallbackProvider mcpToolProvider) {
        this.chatTools = chatTools;
        this.schedulerService = schedulerService;
        this.mcpToolProvider = mcpToolProvider;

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
                .build();

        // Загружаем инструменты MCP при старте (McpConfig уже инициализировал клиентов)
        try {
            mcpToolsCache = mcpToolProvider.getToolCallbacks();
            log.info("MCP: загружено {} инструментов", mcpToolsCache.length);
        } catch (Exception e) {
            log.warn("MCP: ошибка при загрузке инструментов: {}", e.getMessage());
        }
    }

    private ToolCallback[] getMcpTools() {
        return mcpToolsCache;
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
                .tools(chatTools)
                .toolCallbacks(getMcpTools())
                .call()
                .content();
        return Map.of("reply", reply);
    }

    @PostMapping(value = "/api/chat/stream", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ResponseBody
    public Flux<String> stream(@RequestBody ChatRequest req) {
        // GigaChat streaming API returns choices=null in some SSE events during tool calls,
        // causing NPE in GigaChatModel.toChatResponse(). Use call() to avoid this bug.
        return Mono.fromCallable(() -> {
            String content = chatClient.prompt(req.message())
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, req.conversationId()))
                    .tools(chatTools)
                    .toolCallbacks(getMcpTools())
                    .call()
                    .content();
            return content != null ? content : "";
        }).flux().subscribeOn(Schedulers.boundedElastic());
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

    @GetMapping(value = "/api/mcp/tools", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<Map<String, String>> listMcpTools() {
        return Arrays.stream(getMcpTools())
                .map(t -> Map.of(
                        "name", t.getToolDefinition().name(),
                        "description", t.getToolDefinition().description() != null
                                ? t.getToolDefinition().description() : ""))
                .toList();
    }

    @PostMapping(value = "/api/mcp/refresh", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public Map<String, Object> refreshMcpTools() {
        if (mcpToolProvider == null) return Map.of("count", 0, "error", "MCP не настроен");
        try {
            mcpToolsCache = mcpToolProvider.getToolCallbacks();
            log.info("MCP: обновлено {} инструментов", mcpToolsCache.length);
            return Map.of("count", mcpToolsCache.length);
        } catch (Exception e) {
            log.warn("MCP refresh: {}", e.getMessage());
            return Map.of("count", 0, "error", e.getMessage());
        }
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
