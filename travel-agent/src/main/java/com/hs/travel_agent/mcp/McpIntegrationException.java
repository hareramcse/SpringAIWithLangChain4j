package com.hs.travel_agent.mcp;

public class McpIntegrationException extends RuntimeException {

	public McpIntegrationException(String message) {
		super(message);
	}

	public McpIntegrationException(String message, Throwable cause) {
		super(message, cause);
	}
}