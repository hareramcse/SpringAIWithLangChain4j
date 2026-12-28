package com.hs.mcp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;

@Configuration
public class McpServerConfiguration {

	private static final Logger log = LoggerFactory.getLogger(McpServerConfiguration.class);

	private final JacksonMcpJsonMapper jacksonMcpJsonMapper;
	private final ShoppingCartMcpTools shoppingCartMcpTools;

	public McpServerConfiguration(JacksonMcpJsonMapper jacksonMcpJsonMapper, ShoppingCartMcpTools shoppingCartMcpTools) {
		this.jacksonMcpJsonMapper = jacksonMcpJsonMapper;
		this.shoppingCartMcpTools = shoppingCartMcpTools;
	}

	@Bean
	McpSyncServer mcpSyncServer() {
		var transport = new StdioServerTransportProvider(jacksonMcpJsonMapper);
		McpSyncServer server = McpServer.sync(transport)
				.serverInfo("spring-ai-mcp-advance", "1.0.0")
				.capabilities(ServerCapabilities.builder().tools(true).build())
				.build();
		shoppingCartMcpTools.registerOn(server);
		log.info("MCP sync server listening on stdio");
		return server;
	}

}