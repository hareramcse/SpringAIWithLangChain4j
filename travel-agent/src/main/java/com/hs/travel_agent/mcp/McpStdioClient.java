package com.hs.travel_agent.mcp;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.hs.travel_agent.config.TravelIntegrationsProperties.Mcp;

/**
 * MCP JSON-RPC over stdio (same transport as TripMate's AviationStack server).
 */
@Component
public class McpStdioClient {

	private final JsonMapper jsonMapper;
	private final Map<String, Session> sessions = new ConcurrentHashMap<>();

	public McpStdioClient(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	public JsonNode callTool(Mcp config, String toolName, Map<String, Object> arguments) {
		String key = sessionKey(config);
		Session session = sessions.computeIfAbsent(key, k -> startSession(config));
		synchronized (session) {
			try {
				return session.callTool(toolName, arguments);
			} catch (IOException ex) {
				sessions.remove(key);
				throw new McpIntegrationException("MCP stdio call failed: " + ex.getMessage(), ex);
			}
		}
	}

	private static String sessionKey(Mcp config) {
		return String.join("|", config.command(), String.join(" ", config.args()));
	}

	private Session startSession(Mcp config) {
		try {
			var pb = new ProcessBuilder(config.resolvedCommandLine());
			pb.environment().putAll(config.subprocessEnv());
			pb.redirectError(ProcessBuilder.Redirect.INHERIT);
			Process process = pb.start();
			Session session = new Session(process, jsonMapper);
			session.initialize(config.clientNameForMcp());
			return session;
		} catch (IOException ex) {
			throw new McpIntegrationException("Could not start MCP process: " + ex.getMessage(), ex);
		}
	}

	private static final class Session {

		private final Process process;
		private final JsonMapper jsonMapper;
		private final BufferedWriter writer;
		private final BufferedReader reader;

		Session(Process process, JsonMapper jsonMapper) throws IOException {
			this.process = process;
			this.jsonMapper = jsonMapper;
			this.writer = new BufferedWriter(
					new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
			this.reader = new BufferedReader(
					new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
		}

		void initialize(String clientName) throws IOException {
			send(Map.of(
					"jsonrpc", "2.0",
					"id", "init",
					"method", "initialize",
					"params", Map.of(
							"protocolVersion", "2024-11-05",
							"capabilities", Map.of(),
							"clientInfo", Map.of("name", clientName, "version", "1.0"))));
			readResponse("init");
			send(Map.of("jsonrpc", "2.0", "method", "notifications/initialized"));
		}

		JsonNode callTool(String toolName, Map<String, Object> arguments) throws IOException {
			String id = UUID.randomUUID().toString();
			send(Map.of(
					"jsonrpc", "2.0",
					"id", id,
					"method", "tools/call",
					"params", Map.of(
							"name", toolName,
							"arguments", arguments != null ? arguments : Map.of())));
			JsonNode rpc = readResponse(id);
			if (rpc.has("error")) {
				throw new McpIntegrationException("MCP error: " + rpc.get("error"));
			}
			return McpResponseParser.extractStructuredJson(rpc, jsonMapper);
		}

		private void send(Map<String, Object> body) throws IOException {
			writer.write(jsonMapper.writeValueAsString(body));
			writer.write("\n");
			writer.flush();
		}

		private JsonNode readResponse(String expectedId) throws IOException {
			for (int i = 0; i < 50; i++) {
				String line = reader.readLine();
				if (line == null) {
					throw new IOException("MCP process closed stdout");
				}
				line = line.trim();
				if (line.isEmpty()) {
					continue;
				}
				JsonNode node = jsonMapper.readTree(line);
				if (!node.has("id")) {
					continue;
				}
				if (expectedId.equals(node.get("id").asText())) {
					return node;
				}
			}
			throw new IOException("Timed out waiting for MCP response id=" + expectedId);
		}
	}
}