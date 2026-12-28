package com.hs.mcp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.modelcontextprotocol.spec.McpSchema.Tool;

/**
 * Builds MCP {@link Tool} metadata, especially {@code inputSchema} (JSON Schema).
 */
public final class McpJsonSchema {

	private McpJsonSchema() {
	}

	public static Tool tool(String name, String description, Map<String, Map<String, Object>> properties,
			List<String> requiredKeys) {
		return Tool.builder(name, objectSchema(properties, requiredKeys))
				.description(description)
				.build();
	}

	public static Map<String, Object> stringProperty(String description) {
		return Map.of("type", "string", "description", description);
	}

	public static Map<String, Object> integerProperty(String description, int minimum, int maximum) {
		Map<String, Object> schema = new LinkedHashMap<>();
		schema.put("type", "integer");
		schema.put("description", description);
		schema.put("minimum", minimum);
		schema.put("maximum", maximum);
		return schema;
	}

	private static Map<String, Object> objectSchema(Map<String, Map<String, Object>> properties,
			List<String> requiredKeys) {
		Map<String, Object> schema = new LinkedHashMap<>();
		schema.put("type", "object");
		schema.put("properties", properties);
		if (requiredKeys != null && !requiredKeys.isEmpty()) {
			schema.put("required", requiredKeys);
		}
		return schema;
	}

}