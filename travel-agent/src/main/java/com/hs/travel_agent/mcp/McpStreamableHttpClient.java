package com.hs.travel_agent.mcp;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Minimal streamable-HTTP MCP client (JSON-RPC {@code tools/call}).
 */
@Component
public class McpStreamableHttpClient {

	private static final Pattern SSE_DATA = Pattern.compile("^data:\\s*(.+)$", Pattern.MULTILINE);

	private final HttpClient httpClient;
	private final JsonMapper jsonMapper;

	public McpStreamableHttpClient(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
		this.httpClient = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(20))
				.build();
	}

	public JsonNode callTool(String endpointUrl, Map<String, String> extraHeaders, String toolName,
			Map<String, Object> arguments) {
		try {
			initializeIfNeeded(endpointUrl, extraHeaders);
			Map<String, Object> body = Map.of(
					"jsonrpc", "2.0",
					"id", UUID.randomUUID().toString(),
					"method", "tools/call",
					"params", Map.of(
							"name", toolName,
							"arguments", arguments != null ? arguments : Map.of()));
			String responseBody = post(endpointUrl, extraHeaders, body);
			JsonNode root = parseSseOrJson(responseBody);
			if (root.has("error")) {
				throw new McpIntegrationException("MCP error: " + root.get("error"));
			}
			return extractStructuredJson(root);
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new McpIntegrationException("MCP call failed: " + ex.getMessage(), ex);
		} catch (IOException ex) {
			throw new McpIntegrationException("MCP call failed: " + ex.getMessage(), ex);
		}
	}

	private void initializeIfNeeded(String endpointUrl, Map<String, String> extraHeaders)
			throws IOException, InterruptedException {
		Map<String, Object> init = Map.of(
				"jsonrpc", "2.0",
				"id", "init",
				"method", "initialize",
				"params", Map.of(
						"protocolVersion", "2024-11-05",
						"capabilities", Map.of(),
						"clientInfo", Map.of("name", "travel-agent", "version", "1.0")));
		post(endpointUrl, extraHeaders, init);
	}

	private String post(String endpointUrl, Map<String, String> extraHeaders, Map<String, Object> rpcBody)
			throws IOException, InterruptedException {
		String json = jsonMapper.writeValueAsString(rpcBody);
		var builder = HttpRequest.newBuilder()
				.uri(URI.create(endpointUrl))
				.timeout(Duration.ofSeconds(90))
				.header("Content-Type", "application/json")
				.header("Accept", "application/json, text/event-stream")
				.header("User-Agent", "travel-agent/1.0 (MCP streamable-http)")
				.POST(HttpRequest.BodyPublishers.ofString(json));
		for (var e : extraHeaders.entrySet()) {
			builder.header(e.getKey(), e.getValue());
		}
		HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() >= 400) {
			throw new McpIntegrationException(
					"MCP HTTP " + response.statusCode() + ": " + truncate(response.body(), 500));
		}
		return response.body();
	}

	private JsonNode parseSseOrJson(String body) throws IOException {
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
			throw new McpIntegrationException("Unrecognized MCP response format");
		}
		return last;
	}

	private JsonNode extractStructuredJson(JsonNode rpcResponse) throws IOException {
		JsonNode result = rpcResponse.get("result");
		if (result == null) {
			return rpcResponse;
		}
		JsonNode content = result.get("content");
		if (content != null && content.isArray()) {
			for (JsonNode block : content) {
				if (block.hasNonNull("text")) {
					String text = block.get("text").asText();
					JsonNode parsed = jsonMapper.readTree(text);
					if (parsed.has("json")) {
						return parsed.get("json");
					}
					return parsed;
				}
			}
		}
		return result;
	}

	private static String truncate(String value, int max) {
		if (value == null) {
			return "";
		}
		return value.length() <= max ? value : value.substring(0, max) + "...";
	}
}