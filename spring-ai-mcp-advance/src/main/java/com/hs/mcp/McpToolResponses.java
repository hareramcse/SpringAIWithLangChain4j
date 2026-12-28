package com.hs.mcp;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import tools.jackson.databind.json.JsonMapper;

@Component
public class McpToolResponses {

	private static final Logger log = LoggerFactory.getLogger(McpToolResponses.class);

	private final JsonMapper jsonMapper;
	private final JacksonMcpJsonMapper mcpJsonMapper;

	public McpToolResponses(JsonMapper jsonMapper, JacksonMcpJsonMapper mcpJsonMapper) {
		this.jsonMapper = jsonMapper;
		this.mcpJsonMapper = mcpJsonMapper;
	}

	public CallToolResult text(String text) {
		return CallToolResult.builder()
				.content(List.of(new McpSchema.TextContent(text)))
				.build();
	}

	public CallToolResult json(Object payload) {
		try {
			String json = jsonMapper.writeValueAsString(payload);
			return CallToolResult.builder()
					.content(List.of(new McpSchema.TextContent(json)))
					.structuredContent(mcpJsonMapper, json)
					.build();
		}
		catch (Exception e) {
			log.error("Failed to serialize MCP tool result", e);
			return jsonError("SERIALIZATION_ERROR", e.getMessage());
		}
	}

	public CallToolResult jsonError(String code, String message) {
		Map<String, Object> body = Map.of("ok", false, "code", code, "message", message);
		try {
			String json = jsonMapper.writeValueAsString(body);
			return CallToolResult.builder()
					.isError(true)
					.content(List.of(new McpSchema.TextContent(json)))
					.build();
		}
		catch (Exception e) {
			return CallToolResult.builder()
					.isError(true)
					.content(List.of(new McpSchema.TextContent("{\"ok\":false,\"code\":\"" + code + "\"}")))
					.build();
		}
	}

}