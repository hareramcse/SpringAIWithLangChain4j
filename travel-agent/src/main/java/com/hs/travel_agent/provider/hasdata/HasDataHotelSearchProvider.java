package com.hs.travel_agent.provider.hasdata;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import tools.jackson.databind.JsonNode;
import com.hs.travel_agent.config.TravelIntegrationsProperties;
import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.mcp.McpStreamableHttpClient;
import com.hs.travel_agent.provider.HotelSearchProvider;

public class HasDataHotelSearchProvider implements HotelSearchProvider {

	private static final String TOOL_SEARCH = "hasdata_booking_search_getBookingSearchResults";

	private final McpStreamableHttpClient mcp;
	private final TravelIntegrationsProperties.Mcp config;

	public HasDataHotelSearchProvider(McpStreamableHttpClient mcp, TravelIntegrationsProperties properties) {
		this.mcp = mcp;
		this.config = properties.hotelsMcp();
	}

	@Override
	public List<HotelOption> search(TravelRequirements requirements) {
		int nights = nights(requirements);
		Map<String, Object> args = new HashMap<>();
		args.put("keyword", requirements.destinationCity());
		args.put("checkInDate", requirements.departureDate().toString());
		args.put("checkOutDate", requirements.returnDate() != null
				? requirements.returnDate().toString()
				: requirements.departureDate().plusDays(nights).toString());
		args.put("rooms", Math.max(1, requirements.rooms()));
		args.put("adults", Math.max(1, requirements.passengers()));
		args.put("children", 0);
		args.put("sort", "priceLowestFirst");

		JsonNode payload = mcp.callTool(config.url(), config.headersOrEmpty(), TOOL_SEARCH, args);
		JsonNode results = payload.path("results");
		if (!results.isArray() || results.isEmpty()) {
			throw new IllegalStateException("No hotels returned from HasData Booking.com MCP");
		}
		List<HotelOption> options = new ArrayList<>();
		int index = 0;
		for (JsonNode row : results) {
			options.add(mapRow(row, nights, requirements.rooms(), index++));
			if (options.size() >= 10) {
				break;
			}
		}
		return options;
	}

	private static HotelOption mapRow(JsonNode row, int nights, int rooms, int index) {
		String title = row.path("title").asText("Hotel");
		String hotelId = row.has("hotelId")
				? String.valueOf(row.get("hotelId").asLong())
				: UUID.nameUUIDFromBytes((title + index).getBytes()).toString().substring(0, 8);
		String roomType = row.path("room").asText("Standard");
		JsonNode location = row.get("location");
		String loc = location != null
				? location.path("city").asText("") + " " + location.path("address").asText("")
				: "";
		double reviewScore = row.path("reviews").path("score").asDouble(
				row.path("rating").asDouble(0.0));

		BigDecimal total = extractTotalPrice(row);
		BigDecimal nightly = nights > 0
				? total.divide(BigDecimal.valueOf((long) nights * Math.max(1, rooms)), 2, RoundingMode.HALF_UP)
				: total;

		return new HotelOption(
				"HTL-" + hotelId,
				title,
				loc.isBlank() ? "—" : loc.trim(),
				reviewScore,
				roomType,
				nightly,
				nights,
				total,
				true);
	}

	private static BigDecimal extractTotalPrice(JsonNode row) {
		JsonNode price = row.get("price");
		if (price == null) {
			return BigDecimal.ZERO;
		}
		if (price.has("total")) {
			return decimal(price.get("total"));
		}
		if (price.has("raw")) {
			return decimal(price.get("raw"));
		}
		return decimal(price);
	}

	private static BigDecimal decimal(JsonNode node) {
		if (node == null || node.isMissingNode()) {
			return BigDecimal.ZERO;
		}
		if (node.isNumber()) {
			return BigDecimal.valueOf(node.doubleValue()).setScale(2, RoundingMode.HALF_UP);
		}
		String text = node.asText("0").replaceAll("[^0-9.]", "");
		if (text.isBlank()) {
			return BigDecimal.ZERO;
		}
		return new BigDecimal(text).setScale(2, RoundingMode.HALF_UP);
	}

	private static int nights(TravelRequirements requirements) {
		if (requirements.departureDate() == null || requirements.returnDate() == null) {
			return 1;
		}
		return (int) Math.max(1, ChronoUnit.DAYS.between(requirements.departureDate(), requirements.returnDate()));
	}
}