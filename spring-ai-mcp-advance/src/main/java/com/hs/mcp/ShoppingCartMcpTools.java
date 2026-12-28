package com.hs.mcp;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.hs.tool.ShoppingCartMcpService;

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.McpSyncServer;

@Component
public class ShoppingCartMcpTools {

	private static final Logger log = LoggerFactory.getLogger(ShoppingCartMcpTools.class);

	private final ShoppingCartMcpService cartService;
	private final McpToolResponses responses;

	public ShoppingCartMcpTools(ShoppingCartMcpService cartService, McpToolResponses responses) {
		this.cartService = cartService;
		this.responses = responses;
	}

	public void registerOn(McpSyncServer server) {
		server.addTool(addToCart());
		server.addTool(removeFromCart());
		server.addTool(getCartContents());
		server.addTool(getCartTotal());
		server.addTool(suggestItems());
		server.addTool(ping());
		log.info("Registered 6 MCP shopping-cart tools");
	}

	private SyncToolSpecification addToCart() {
		return SyncToolSpecification.builder()
				.tool(McpJsonSchema.tool("addToCart",
						"Add a product to the shopping cart. Available products: iPhone, MacBook Air, Boat Airdopes.",
						Map.of(
								"productName", McpJsonSchema.stringProperty("Name of the product"),
								"quantity", McpJsonSchema.integerProperty("Number of items to add", 1, 999)),
						List.of("productName", "quantity")))
				.callHandler((exchange, request) -> {
					var args = McpToolArguments.mapOrEmpty(request.arguments());
					String productName = McpToolArguments.optionalString(args, "productName", "");
					int quantity = McpToolArguments.clampedInt(args, "quantity", 1, 1, 999);
					log.info("addToCart productName={} quantity={}", productName, quantity);
					return responses.text(cartService.addToCart(productName, quantity));
				})
				.build();
	}

	private SyncToolSpecification removeFromCart() {
		return SyncToolSpecification.builder()
				.tool(McpJsonSchema.tool("removeCart",
						"Remove a product line from the shopping cart (by product name).",
						Map.of("productName", McpJsonSchema.stringProperty("Product name to remove")),
						List.of("productName")))
				.callHandler((exchange, request) -> {
					var args = McpToolArguments.mapOrEmpty(request.arguments());
					String productName = McpToolArguments.optionalString(args, "productName", "");
					log.info("removeCart productName={}", productName);
					return responses.text(cartService.removeCart(productName));
				})
				.build();
	}

	private SyncToolSpecification getCartContents() {
		return SyncToolSpecification.builder()
				.tool(McpJsonSchema.tool("getCarts",
						"List all line items currently in the shopping cart (read-only).",
						Map.of(),
						List.of()))
				.callHandler((exchange, request) -> responses.text(cartService.getCarts().toString()))
				.build();
	}

	private SyncToolSpecification getCartTotal() {
		return SyncToolSpecification.builder()
				.tool(McpJsonSchema.tool("getCartTotal",
						"Return the sum of line totals for the shopping cart (read-only).",
						Map.of(),
						List.of()))
				.callHandler((exchange, request) -> responses.text(String.valueOf(cartService.getCartTotal())))
				.build();
	}

	private SyncToolSpecification suggestItems() {
		return SyncToolSpecification.builder()
				.tool(McpJsonSchema.tool("suggestItems",
						"Suggest catalog products from a free-text query (e.g. phone, laptop, audio). "
								+ "Prioritizes items not already in the cart. Read-only.",
						Map.of(
								"query", McpJsonSchema.stringProperty("Search text (case-insensitive)."),
								"limit", McpJsonSchema.integerProperty("Max suggestions to return", 1, 20)),
						List.of()))
				.callHandler((exchange, request) -> {
					var args = McpToolArguments.mapOrEmpty(request.arguments());
					String query = McpToolArguments.optionalString(args, "query", "");
					int limit = McpToolArguments.clampedInt(args, "limit", 5, 1, 20);
					return responses.json(cartService.suggestItems(query, limit));
				})
				.build();
	}

	private SyncToolSpecification ping() {
		return SyncToolSpecification.builder()
				.tool(McpJsonSchema.tool("ping",
						"Connectivity check: returns pong if the MCP server is alive.",
						Map.of(),
						List.of()))
				.callHandler((exchange, request) -> responses.text(cartService.ping()))
				.build();
	}

}