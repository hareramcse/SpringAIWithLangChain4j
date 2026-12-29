package com.hs.travel_agent.provider.aviationstack;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;
import com.hs.travel_agent.config.TravelIntegrationsProperties;
import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.TravelCatalog;
import com.hs.travel_agent.domain.TravelClass;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.provider.FlightSearchProvider;
import com.hs.travel_agent.provider.weather.WeatherApiKeys;

/**
 * Flight schedules via Aviationstack HTTP API (same data as TripMate's {@code aviationstack_mcp} tools).
 */
public class AviationStackFlightSearchProvider implements FlightSearchProvider {

	private final AviationStackHttpClient api;
	private final TravelIntegrationsProperties.Mcp config;

	public AviationStackFlightSearchProvider(JsonMapper jsonMapper, TravelIntegrationsProperties properties) {
		this.config = properties.flightsMcp();
		String base = config.url() != null && !config.url().isBlank() ? config.url() : null;
		this.api = new AviationStackHttpClient(jsonMapper, base);
	}

	@Override
	public boolean indicativeFaresOnly() {
		return true;
	}

	@Override
	public List<FlightOption> search(TravelRequirements requirements) {
		String apiKey = WeatherApiKeys.normalize(config.apiKey());
		if (apiKey.isBlank()) {
			throw new IllegalStateException(
					"AVIATIONSTACK_API_KEY is not set — add it to .env (same key as TripMate).");
		}
		String depIata = TravelCatalog.airportCode(requirements.sourceCity());
		String arrIata = TravelCatalog.airportCode(requirements.destinationCity());
		LocalDate depart = requirements.departureDate();
		if (depart == null) {
			return List.of();
		}

		JsonNode rows;
		try {
			rows = fetchSchedules(api, depIata, arrIata, depart, apiKey);
		} catch (Exception ex) {
			throw new IllegalStateException("Aviationstack flight search failed: " + ex.getMessage(), ex);
		}
		if (!rows.isArray() || rows.isEmpty()) {
			throw new IllegalStateException(
					"No flight schedules from Aviationstack for "
							+ depIata
							+ "→"
							+ arrIata
							+ " on "
							+ depart
							+ ". Free plans do not support future-schedule API; historical/live lookups also returned nothing. "
							+ "Try a departure in the past year, or upgrade your Aviationstack plan.");
		}

		List<FlightOption> options = new ArrayList<>();
		int index = 0;
		for (JsonNode row : rows) {
			if (!matchesRoute(row, arrIata)) {
				continue;
			}
			options.add(mapRow(row, requirements, depart, index++));
			if (options.size() >= 12) {
				break;
			}
		}
		return options;
	}

	private static JsonNode fetchSchedules(
			AviationStackHttpClient api,
			String depIata,
			String arrIata,
			LocalDate depart,
			String apiKey) throws Exception {
		LocalDate today = LocalDate.now();
		Exception lastFailure = null;

		if (!depart.isBefore(today)) {
			try {
				JsonNode rows = api.futureDepartures(depIata, depart, 30, apiKey);
				if (hasRows(rows)) {
					return rows;
				}
			} catch (Exception ex) {
				lastFailure = ex;
				if (!isRecoverablePlanError(ex)) {
					throw ex;
				}
			}
		}

		try {
			JsonNode rows = api.historicalRoute(depIata, arrIata, depart, 30, apiKey);
			if (hasRows(rows)) {
				return rows;
			}
		} catch (Exception ex) {
			lastFailure = ex;
			if (!depart.isAfter(today) && !isRecoverablePlanError(ex)) {
				throw ex;
			}
		}

		if (depart.isAfter(today)) {
			LocalDate reference = referenceScheduleDate(depart, today);
			try {
				JsonNode rows = api.historicalRoute(depIata, arrIata, reference, 30, apiKey);
				if (hasRows(rows)) {
					return rows;
				}
			} catch (Exception ex) {
				lastFailure = ex;
				if (!isRecoverablePlanError(ex)) {
					throw ex;
				}
			}
		}

		try {
			JsonNode rows = api.liveRoute(depIata, arrIata, 30, apiKey);
			if (hasRows(rows)) {
				return rows;
			}
		} catch (Exception ex) {
			lastFailure = ex;
			if (!isRecoverablePlanError(ex)) {
				throw ex;
			}
		}

		if (lastFailure != null && !isRecoverablePlanError(lastFailure)) {
			throw lastFailure;
		}
		return JsonNodeFactory.instance.arrayNode();
	}

	static LocalDate referenceScheduleDate(LocalDate requested, LocalDate today) {
		if (!requested.isAfter(today)) {
			return requested;
		}
		LocalDate candidate = requested;
		while (candidate.isAfter(today)) {
			candidate = candidate.minusYears(1);
		}
		if (candidate.isBefore(today.minusYears(5))) {
			return today.minusDays(14);
		}
		return candidate;
	}

	private static boolean hasRows(JsonNode rows) {
		return rows != null && rows.isArray() && !rows.isEmpty();
	}

	static boolean isRecoverablePlanError(Exception ex) {
		String msg = ex != null ? ex.getMessage() : null;
		if (msg == null || msg.isBlank()) {
			return true;
		}
		String lower = msg.toLowerCase(Locale.ROOT);
		return lower.contains("access restricted")
				|| lower.contains("subscription plan")
				|| lower.contains("does not support")
				|| lower.contains("not supported on your");
	}

	private static boolean matchesRoute(JsonNode row, String arrIata) {
		String arrival = firstText(row, "arrival_airport_code", "arrival_airport");
		if (arrival == null) {
			return true;
		}
		return arrIata.equalsIgnoreCase(arrival.trim())
				|| arrival.toUpperCase(Locale.ROOT).contains(arrIata);
	}

	private static FlightOption mapRow(JsonNode row, TravelRequirements req, LocalDate depart, int index) {
		String airline = firstText(row, "airline");
		String flightNumber = firstText(row, "flight_number");
		if (flightNumber == null) {
			flightNumber = "—";
		}
		LocalDateTime departure = parseTime(
				firstText(row, "departure_scheduled_time", "departure_time"),
				depart,
				LocalTime.of(9, 0));
		LocalDateTime arrival = parseTime(
				firstText(row, "arrival_scheduled_time", "arrival_time"),
				depart,
				departure.toLocalTime());
		if (!arrival.isAfter(departure)) {
			arrival = departure.plusHours(2);
		}
		long minutes = java.time.Duration.between(departure, arrival).toMinutes();
		String duration = (minutes / 60) + "h " + (minutes % 60) + "m";

		BigDecimal price = estimatedFare(req);
		String id = "AV-" + UUID.nameUUIDFromBytes((airline + flightNumber + departure + index).getBytes())
				.toString().substring(0, 8).toUpperCase();

		return new FlightOption(
				id,
				airline != null ? airline : "Airline",
				flightNumber,
				req.sourceCity(),
				req.destinationCity(),
				departure,
				arrival,
				duration,
				price,
				0);
	}

	private static BigDecimal estimatedFare(TravelRequirements req) {
		BigDecimal base = BigDecimal.valueOf(4800);
		BigDecimal mult = switch (req.travelClass() != null ? req.travelClass() : TravelClass.ECONOMY) {
			case BUSINESS -> new BigDecimal("2.15");
			case PREMIUM_ECONOMY -> new BigDecimal("1.45");
			default -> BigDecimal.ONE;
		};
		int pax = Math.max(1, req.passengers());
		return base.multiply(mult).multiply(BigDecimal.valueOf(pax)).setScale(2, RoundingMode.HALF_UP);
	}

	private static LocalDateTime parseTime(String raw, LocalDate date, LocalTime fallback) {
		if (raw == null || raw.isBlank()) {
			return LocalDateTime.of(date, fallback);
		}
		try {
			if (raw.contains("T")) {
				LocalDateTime parsed = LocalDateTime.parse(raw.substring(0, Math.min(raw.length(), 19)));
				return LocalDateTime.of(date, parsed.toLocalTime());
			}
			LocalTime time = LocalTime.parse(raw, DateTimeFormatter.ofPattern("HH:mm"));
			return LocalDateTime.of(date, time);
		} catch (DateTimeParseException ex) {
			return LocalDateTime.of(date, fallback);
		}
	}

	private static String firstText(JsonNode row, String... fields) {
		for (String field : fields) {
			JsonNode v = row.get(field);
			if (v != null && !v.isNull() && !v.asText().isBlank()) {
				return v.asText();
			}
		}
		return null;
	}
}