package com.hs.travel_agent.api;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.hs.travel_agent.domain.TravelCatalog;

/** Minimal rule-based parse for optional natural-language trip hints. */
public final class SimpleTripParser {

	private static final Pattern FROM_TO = Pattern.compile(
			"(?i)from\\s+([\\w\\s]+?)\\s+to\\s+([\\w\\s]+?)(?:\\s|$|,|\\.)");

	private SimpleTripParser() {
	}

	public static Optional<RouteHint> route(String naturalLanguage) {
		if (naturalLanguage == null || naturalLanguage.isBlank()) {
			return Optional.empty();
		}
		Matcher m = FROM_TO.matcher(naturalLanguage.trim());
		if (!m.find()) {
			return Optional.empty();
		}
		String from = matchCity(m.group(1));
		String to = matchCity(m.group(2));
		if (from == null || to == null) {
			return Optional.empty();
		}
		return Optional.of(new RouteHint(from, to));
	}

	private static String matchCity(String raw) {
		String trimmed = raw.trim();
		return TravelCatalog.find(trimmed).map(TravelCatalog.City::name).orElse(null);
	}

	public record RouteHint(String sourceCity, String destinationCity) {
	}
}