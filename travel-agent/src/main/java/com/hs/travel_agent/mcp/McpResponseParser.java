package com.hs.travel_agent.mcp;

import java.io.IOException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class McpResponseParser {

	private McpResponseParser() {
	}

	static JsonNode extractStructuredJson(JsonNode rpcResponse, JsonMapper jsonMapper) throws IOException {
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
						if (parsed.has("json")) {
							return parsed.get("json");
						}
						return parsed;
					}
					return jsonMapper.getNodeFactory().textNode(text);
				}
			}
		}
		return result;
	}
}