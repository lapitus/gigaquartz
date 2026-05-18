package com.lapitus.gigaquartz.mcp;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

public class McpToolCallback implements ToolCallback {

    private final ToolDefinition definition;
    private final HttpStreamableMcpClient client;
    private final String toolName;

    public McpToolCallback(HttpStreamableMcpClient.McpTool tool, HttpStreamableMcpClient client) {
        this.toolName = tool.name();
        this.client = client;
        this.definition = ToolDefinition.builder()
                .name(tool.name())
                .description(tool.description())
                .inputSchema(tool.inputSchema())
                .build();
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return definition;
    }

    @Override
    public String call(String toolInput) {
        return client.callTool(toolName, toolInput);
    }
}
