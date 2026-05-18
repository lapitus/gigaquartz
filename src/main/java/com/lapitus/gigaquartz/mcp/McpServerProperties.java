package com.lapitus.gigaquartz.mcp;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

@ConfigurationProperties(prefix = "gigaquartz.mcp")
public class McpServerProperties {

    private Map<String, ServerConfig> connections = new LinkedHashMap<>();

    public Map<String, ServerConfig> getConnections() { return connections; }
    public void setConnections(Map<String, ServerConfig> c) { this.connections = c; }

    public static class ServerConfig {
        private String url;
        private String endpoint = "/mcp";

        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
        public String getEndpoint() { return endpoint; }
        public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    }
}
