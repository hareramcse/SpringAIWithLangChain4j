package com.hs.travel_agent.mcp;

import java.util.Map;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import com.hs.travel_agent.config.TravelIntegrationsProperties.Mcp;

/**
 * Calls MCP tools over HTTP (e.g. Tavily {@code tavily_search}).
 */
@Component
public class McpToolClient {

	private final McpStreamableHttpClient http;

	public McpToolClient(McpStreamableHttpClient http) {
		this.http = http;
	}

	public JsonNode callTool(Mcp config, String toolName, Map<String, Object> arguments) {
		if (config.url() == null || config.url().isBlank()) {
			throw new McpIntegrationException("MCP HTTP url is not configured");
		}
		return http.callTool(config.url(), config.headersOrEmpty(), toolName, arguments);
	}
}