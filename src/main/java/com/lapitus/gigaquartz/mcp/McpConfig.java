package com.lapitus.gigaquartz.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.StaticToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Configuration
@EnableConfigurationProperties(McpServerProperties.class)
public class McpConfig {

    private static final Logger log = LoggerFactory.getLogger(McpConfig.class);

    @Bean
    public ToolCallbackProvider mcpToolCallbackProvider(McpServerProperties props, ObjectMapper mapper) {
        List<ToolCallback> callbacks = new ArrayList<>();

        for (Map.Entry<String, McpServerProperties.ServerConfig> entry : props.getConnections().entrySet()) {
            String name = entry.getKey();
            McpServerProperties.ServerConfig cfg = entry.getValue();

            try {
                HttpStreamableMcpClient client =
                        new HttpStreamableMcpClient(name, cfg.getUrl(), cfg.getEndpoint(), mapper);
                client.initialize();

                List<HttpStreamableMcpClient.McpTool> tools = client.listTools();
                for (HttpStreamableMcpClient.McpTool tool : tools) {
                    callbacks.add(new McpToolCallback(tool, client));
                }
                log.info("MCP [{}]: подключено, инструментов: {}", name, tools.size());
            } catch (Exception e) {
                log.warn("MCP [{}]: не удалось инициализировать: {}", name, e.getMessage());
            }
        }

        if (callbacks.isEmpty()) {
            log.debug("MCP: нет подключённых серверов или инструментов");
        }

        return new StaticToolCallbackProvider(callbacks);
    }
}
