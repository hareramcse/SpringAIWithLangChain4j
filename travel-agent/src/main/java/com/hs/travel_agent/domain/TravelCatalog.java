package com.hs.travel_agent.domain;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class TravelCatalog {

	public record City(String name, String iata) {
	}

	private static final List<City> CITIES = List.of(
			new City("Bengaluru", "BLR"),
			new City("Chennai", "MAA"),
			new City("Delhi", "DEL"),
			new City("Goa", "GOI"),
			new City("Hyderabad", "HYD"),
			new City("Jaipur", "JAI"),
			new City("Kochi", "COK"),
			new City("Kolkata", "CCU"),
			new City("Mumbai", "BOM"),
			new City("Pune", "PNQ"));

	private TravelCatalog() {
	}

	public static List<City> cities() {
		return CITIES;
	}

	private static final java.util.Map<String, String> CITY_ALIASES = java.util.Map.of(
			"bangalore", "Bengaluru",
			"bengaluru", "Bengaluru",
			"mumbai", "Mumbai",
			"bombay", "Mumbai",
			"new delhi", "Delhi",
			"delhi ncr", "Delhi");

	public static Optional<City> find(String cityName) {
		if (cityName == null || cityName.isBlank()) {
			return Optional.empty();
		}
		String key = cityName.trim();
		String normalized = CITY_ALIASES.getOrDefault(key.toLowerCase(Locale.ROOT), key);
		return CITIES.stream()
				.filter(c -> c.name().equalsIgnoreCase(normalized) || c.iata().equalsIgnoreCase(normalized))
				.findFirst();
	}

	public static String airportCode(String cityOrCode) {
		return find(cityOrCode).map(City::iata).orElse(cityOrCode);
	}

	public static String displayName(String cityOrCode) {
		return find(cityOrCode).map(City::name).orElse(cityOrCode);
	}

	public static void validateRoute(String source, String destination) {
		if (source == null || destination == null || source.isBlank() || destination.isBlank()) {
			throw new IllegalArgumentException("From and To are required");
		}
		if (source.trim().equalsIgnoreCase(destination.trim())) {
			throw new IllegalArgumentException("From and To must be different");
		}
		if (find(source).isEmpty()) {
			throw new IllegalArgumentException("Unknown origin: " + source);
		}
		if (find(destination).isEmpty()) {
			throw new IllegalArgumentException("Unknown destination: " + destination);
		}
	}
}