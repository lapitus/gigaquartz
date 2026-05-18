package com.lapitus.gigaquartz.mcp;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Клиент MCP HTTP Streamable транспорта (спецификация 2025-03-26).
 * Отправляет JSON-RPC запросы через POST и обрабатывает ответы в формате JSON или SSE.
 */
public class HttpStreamableMcpClient {

    private static final Logger log = LoggerFactory.getLogger(HttpStreamableMcpClient.class);

    private final String serverName;
    private final URI endpoint;
    private final ObjectMapper mapper;
    private final HttpClient http;
    private final AtomicInteger idSeq = new AtomicInteger(1);

    private volatile String sessionId;

    public HttpStreamableMcpClient(String serverName, String baseUrl, String endpointPath, ObjectMapper mapper) {
        this.serverName = serverName;
        this.endpoint = URI.create(baseUrl.replaceAll("/+$", "") + endpointPath);
        this.mapper = mapper;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public void initialize() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("protocolVersion", "2024-11-05");
        params.put("capabilities", Map.of());
        params.put("clientInfo", Map.of("name", "gigaquartz", "version", "1.0.0"));

        JsonNode result = rpc("initialize", params);
        log.debug("MCP [{}]: initialize → {}", serverName, result);

        // После инициализации отправляем нотификацию (fire-and-forget)
        Map<String, Object> notif = new LinkedHashMap<>();
        notif.put("jsonrpc", "2.0");
        notif.put("method", "notifications/initialized");
        postRaw(notif);
    }

    public List<McpTool> listTools() {
        JsonNode result = rpc("tools/list", null);
        List<McpTool> tools = new ArrayList<>();
        JsonNode toolsNode = result.path("tools");
        if (toolsNode.isArray()) {
            for (JsonNode tool : toolsNode) {
                JsonNode schemaNode = tool.path("inputSchema");
                String schema = schemaNode.isMissingNode() ? "{}" : normalizeSchema(schemaNode);
                tools.add(new McpTool(
                        tool.path("name").asText(),
                        tool.path("description").asText(""),
                        schema
                ));
            }
        }
        return tools;
    }

    /**
     * GigaChat requires every "type":"object" node in the schema to have a "properties" field.
     * Without it, the API returns HTTP 422 "Field 'properties.body.properties' is missing".
     */
    private String normalizeSchema(JsonNode schema) {
        try {
            JsonNode copy = schema.deepCopy();
            ensureObjectProperties(copy);
            return mapper.writeValueAsString(copy);
        } catch (Exception e) {
            return schema.toString();
        }
    }

    private void ensureObjectProperties(JsonNode node) {
        if (!(node instanceof com.fasterxml.jackson.databind.node.ObjectNode obj)) return;
        if ("object".equals(obj.path("type").asText("")) && !obj.has("properties")) {
            obj.set("properties", mapper.createObjectNode());
        }
        JsonNode props = obj.path("properties");
        if (props.isObject()) {
            props.fields().forEachRemaining(e -> ensureObjectProperties(e.getValue()));
        }
        JsonNode items = obj.path("items");
        if (items.isObject()) {
            ensureObjectProperties(items);
        }
    }

    public String callTool(String toolName, String argumentsJson) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("name", toolName);
        try {
            params.put("arguments", mapper.readValue(argumentsJson, new TypeReference<Map<String, Object>>() {}));
        } catch (Exception e) {
            params.put("arguments", Map.of());
        }

        JsonNode result = rpc("tools/call", params);

        // Собираем текстовый контент из content[]
        StringBuilder sb = new StringBuilder();
        JsonNode content = result.path("content");
        if (content.isArray()) {
            for (JsonNode item : content) {
                if ("text".equals(item.path("type").asText())) {
                    sb.append(item.path("text").asText());
                }
            }
        } else if (result.isTextual()) {
            sb.append(result.asText());
        }
        return sb.isEmpty() ? result.toString() : sb.toString();
    }

    // --- внутренние методы ---

    private JsonNode rpc(String method, Object params) {
        int id = idSeq.getAndIncrement();

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("jsonrpc", "2.0");
        req.put("id", id);
        req.put("method", method);
        if (params != null) req.put("params", params);

        HttpResponse<String> resp = postRaw(req);
        if (resp == null) throw new RuntimeException("MCP [" + serverName + "] не ответил на " + method);

        // Сохраняем session id, если сервер его вернул
        resp.headers().firstValue("Mcp-Session-Id").ifPresent(s -> this.sessionId = s);

        String contentType = resp.headers().firstValue("Content-Type").orElse("");
        JsonNode node = parseBody(resp.body(), contentType, id);

        if (node.has("error")) {
            throw new RuntimeException("MCP [" + serverName + "] error: " + node.get("error"));
        }
        return node.path("result");
    }

    private HttpResponse<String> postRaw(Object payload) {
        try {
            String body = mapper.writeValueAsString(payload);
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(endpoint)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json, text/event-stream")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .timeout(Duration.ofSeconds(30));
            if (sessionId != null) builder.header("Mcp-Session-Id", sessionId);

            return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            log.warn("MCP [{}]: ошибка запроса: {}", serverName, e.getMessage());
            return null;
        }
    }

    /**
     * Разбирает ответ: поддерживает application/json и text/event-stream.
     * Для SSE ищет первое событие с полями result/error.
     */
    private JsonNode parseBody(String body, String contentType, int requestId) {
        if (contentType.contains("text/event-stream")) {
            for (String line : body.split("\n")) {
                line = line.trim();
                if (line.startsWith("data:")) {
                    String data = line.substring(5).trim();
                    if (data.isEmpty() || "[DONE]".equals(data)) continue;
                    try {
                        JsonNode node = mapper.readTree(data);
                        if (node.has("result") || node.has("error")) return node;
                    } catch (Exception ignored) {}
                }
            }
            throw new RuntimeException("MCP [" + serverName + "]: пустой SSE-поток");
        }
        try {
            return mapper.readTree(body);
        } catch (Exception e) {
            throw new RuntimeException("MCP [" + serverName + "]: не удалось разобрать ответ: " + body, e);
        }
    }

    public record McpTool(String name, String description, String inputSchema) {}
}
