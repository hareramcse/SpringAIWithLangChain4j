package com.hs.travel_agent.provider.octotrip;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import tools.jackson.databind.JsonNode;
import com.hs.travel_agent.config.TravelIntegrationsProperties;
import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.TravelCatalog;
import com.hs.travel_agent.domain.TravelClass;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.mcp.McpStreamableHttpClient;
import com.hs.travel_agent.provider.FlightSearchProvider;

public class OctoTripFlightSearchProvider implements FlightSearchProvider {

	private static final String TOOL_SEARCH = "search";

	private final McpStreamableHttpClient mcp;
	private final TravelIntegrationsProperties.Mcp config;

	public OctoTripFlightSearchProvider(McpStreamableHttpClient mcp, TravelIntegrationsProperties properties) {
		this.mcp = mcp;
		this.config = properties.flightsMcp();
	}

	@Override
	public List<FlightOption> search(TravelRequirements requirements) {
		Map<String, Object> args = new HashMap<>();
		args.put("origin", TravelCatalog.airportCode(requirements.sourceCity()));
		args.put("destination", TravelCatalog.airportCode(requirements.destinationCity()));
		args.put("departure_date", requirements.departureDate().toString());
		if (requirements.returnDate() != null) {
			args.put("return_date", requirements.returnDate().toString());
		}
		args.put("adults", Math.max(1, requirements.passengers()));
		args.put("trip_class", travelClass(requirements.travelClass()));
		args.put("currency", "INR");
		args.put("locale", "en");

		JsonNode payload = mcp.callTool(config.url(), config.headersOrEmpty(), TOOL_SEARCH, args);
		JsonNode results = payload.has("results") ? payload.get("results") : payload;
		if (!results.isArray() || results.isEmpty()) {
			throw new IllegalStateException("No flights returned from OctoTrip MCP");
		}
		List<FlightOption> options = new ArrayList<>();
		int index = 0;
		for (JsonNode row : results) {
			options.add(mapRow(row, requirements, index++));
			if (options.size() >= 12) {
				break;
			}
		}
		return options;
	}

	private static FlightOption mapRow(JsonNode row, TravelRequirements req, int index) {
		String airline = text(row, "airline", "Unknown");
		JsonNode flightNumbers = row.get("flight_numbers");
		String flightNumber = flightNumbers != null && flightNumbers.isArray() && !flightNumbers.isEmpty()
				? flightNumbers.get(0).asText()
				: "—";
		int stops = row.path("stops").asInt(row.path("is_direct").asBoolean(false) ? 0 : 1);
		int durationMin = row.path("total_duration_minutes").asInt(0);
		String duration = durationMin > 0 ? (durationMin / 60) + "h " + (durationMin % 60) + "m" : "—";

		JsonNode outbound = row.get("outbound");
		LocalDate departDate = req.departureDate();
		LocalDateTime departure = parseLegTime(outbound, "departure", departDate, LocalTime.of(9, 0));
		LocalDateTime arrival = parseLegTime(outbound, "arrival", departDate, null);
		if (arrival == null || !arrival.isAfter(departure)) {
			arrival = departure.plusHours(2);
		}

		BigDecimal price = BigDecimal.valueOf(row.path("price").asDouble(0))
				.setScale(2, RoundingMode.HALF_UP);
		String id = "OCTO-" + UUID.nameUUIDFromBytes((airline + flightNumber + departure + index).getBytes())
				.toString().substring(0, 8).toUpperCase();

		return new FlightOption(
				id,
				airline,
				flightNumber,
				req.sourceCity(),
				req.destinationCity(),
				departure,
				arrival,
				duration,
				price,
				stops);
	}

	private static LocalDateTime parseLegTime(JsonNode leg, String prefix, LocalDate defaultDate, LocalTime fallback) {
		if (leg == null || leg.isMissingNode()) {
			return fallback != null ? LocalDateTime.of(defaultDate, fallback) : null;
		}
		String dateStr = leg.path(prefix + "_date").asText(null);
		String timeStr = leg.path(prefix + "_time").asText(null);
		if (timeStr == null) {
			return null;
		}
		LocalDate date = dateStr != null ? LocalDate.parse(dateStr) : defaultDate;
		LocalTime time = LocalTime.parse(timeStr, DateTimeFormatter.ofPattern("HH:mm"));
		return LocalDateTime.of(date, time);
	}

	private static String travelClass(TravelClass travelClass) {
		if (travelClass == TravelClass.BUSINESS) {
			return "C";
		}
		return "Y";
	}

	private static String text(JsonNode node, String field, String defaultValue) {
		JsonNode v = node.get(field);
		return v != null && !v.isNull() ? v.asText(defaultValue) : defaultValue;
	}
}