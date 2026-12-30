package com.hs.travel_agent.mcp;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Minimal MCP over HTTP: JSON-RPC {@code initialize} then {@code tools/call}.
 * Used by {@link com.hs.travel_agent.provider.tavily.TavilyHotelSearchProvider} → {@code tavily_search}.
 */
@Component
public class McpHttpClient {

	private static final Pattern SSE_DATA = Pattern.compile("^data:\\s*(.+)$", Pattern.MULTILINE);

	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
	private final JsonMapper jsonMapper;

	public McpHttpClient(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	public JsonNode callTool(String endpointUrl, String toolName, Map<String, Object> arguments) {
		try {
			rpc(endpointUrl, Map.of(
					"jsonrpc", "2.0",
					"id", "init",
					"method", "initialize",
					"params", Map.of(
							"protocolVersion", "2024-11-05",
							"capabilities", Map.of(),
							"clientInfo", Map.of("name", "travel-agent", "version", "1.0"))));
			JsonNode root = rpc(endpointUrl, Map.of(
					"jsonrpc", "2.0",
					"id", UUID.randomUUID().toString(),
					"method", "tools/call",
					"params", Map.of(
							"name", toolName,
							"arguments", arguments != null ? arguments : Map.of())));
			if (root.has("error")) {
				throw new McpIntegrationException("MCP error: " + root.get("error"));
			}
			return toolResult(root);
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new McpIntegrationException("MCP call failed: " + ex.getMessage(), ex);
		} catch (IOException ex) {
			throw new McpIntegrationException("MCP call failed: " + ex.getMessage(), ex);
		}
	}

	private JsonNode rpc(String endpointUrl, Map<String, Object> body)
			throws IOException, InterruptedException {
		String json = jsonMapper.writeValueAsString(body);
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(endpointUrl))
				.timeout(Duration.ofSeconds(90))
				.header("Content-Type", "application/json")
				.header("Accept", "application/json, text/event-stream")
				.POST(HttpRequest.BodyPublishers.ofString(json))
				.build();
		HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() >= 400) {
			throw new McpIntegrationException("MCP HTTP " + response.statusCode());
		}
		return parseBody(response.body());
	}

	private JsonNode parseBody(String body) throws IOException {
		if (body == null || body.isBlank()) {
			throw new McpIntegrationException("Empty MCP response");
		}
		String trimmed = body.trim();
		if (trimmed.startsWith("{")) {
			return jsonMapper.readTree(trimmed);
		}
		Matcher matcher = SSE_DATA.matcher(body);
		JsonNode last = null;
		while (matcher.find()) {
			last = jsonMapper.readTree(matcher.group(1).trim());
		}
		if (last == null) {
			throw new McpIntegrationException("Unrecognized MCP response");
		}
		return last;
	}

	private JsonNode toolResult(JsonNode rpcResponse) throws IOException {
		JsonNode result = rpcResponse.get("result");
		if (result == null) {
			return rpcResponse;
		}
		JsonNode content = result.get("content");
		if (content != null && content.isArray()) {
			for (JsonNode block : content) {
				if (block.hasNonNull("text")) {
					String text = block.get("text").asText();
					if (text.startsWith("{") || text.startsWith("[")) {
						JsonNode parsed = jsonMapper.readTree(text);
						return parsed.has("json") ? parsed.get("json") : parsed;
					}
					return jsonMapper.getNodeFactory().textNode(text);
				}
			}
		}
		return result;
	}
}