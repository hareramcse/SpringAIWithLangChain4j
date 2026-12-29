package com.hs.travel_agent.mcp;

import java.util.Map;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import com.hs.travel_agent.config.TravelIntegrationsProperties.Mcp;

@Component
public class McpToolClient {

	private final McpStreamableHttpClient http;
	private final McpStdioClient stdio;

	public McpToolClient(McpStreamableHttpClient http, McpStdioClient stdio) {
		this.http = http;
		this.stdio = stdio;
	}

	public JsonNode callTool(Mcp config, String toolName, Map<String, Object> arguments) {
		if (config.isStdio()) {
			return stdio.callTool(config, toolName, arguments);
		}
		if (config.url() == null || config.url().isBlank()) {
			throw new McpIntegrationException("MCP HTTP url is not configured");
		}
		return http.callTool(config.url(), config.headersOrEmpty(), toolName, arguments);
	}
}