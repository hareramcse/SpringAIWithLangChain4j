package com.hs.travel_agent.llm;

import java.time.LocalDate;
import java.time.Month;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.hs.travel_agent.domain.TravelCatalog;
import com.hs.travel_agent.domain.TravelClass;

/** Rule-based extraction when LLM is off or as a post-processor merge. */
final class TripTextRules {

	private static final Pattern ADULTS = Pattern.compile("(?i)(\\d+)\\s+adults?");
	private static final Pattern PAX = Pattern.compile("(?i)(\\d+)\\s+(?:passengers?|people|travell?ers?)");
	private static final Pattern BUDGET = Pattern.compile(
			"(?i)(?:under|below|max(?:imum)?|budget|within)\\s+(?:₹|rs\\.?|inr\\s*)?(\\d[\\d,]*)(?:\\s*(thousand|k|lakh|lac))?");
	private static final Pattern NON_STOP = Pattern.compile("(?i)non[- ]?stop|direct\\s+flight|no\\s+stops?");
	private static final Pattern ONE_STOP = Pattern.compile("(?i)(?:up\\s+to\\s+)?(?:one|1)\\s+stop");
	private static final Pattern DATE = Pattern.compile(
			"(?i)(\\d{1,2})(?:st|nd|rd|th)?\\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+(\\d{4})");
	private static final Pattern FROM_TO = Pattern.compile(
			"(?i)from\\s+([\\w\\s]+?)\\s+to\\s+([\\w\\s]+?)(?:\\s|$|,|\\.)");

	private TripTextRules() {
	}

	static TripParseResult parse(String text, LocalDate today) {
		if (text == null || text.isBlank()) {
			return null;
		}
		String raw = text.trim();
		String source = null;
		String dest = null;
		var route = routeFromTo(raw);
		if (route.isPresent()) {
			source = route.get().source();
			dest = route.get().destination();
		} else {
			var arrow = Pattern.compile("(?i)([\\w\\s]+?)\\s+to\\s+([\\w\\s]+?)(?:\\s+in\\s+|\\s+on\\s+|,|\\.|$)")
					.matcher(raw);
			if (arrow.find()) {
				source = city(arrow.group(1));
				dest = city(arrow.group(2));
			}
		}

		Integer passengers = intGroup(ADULTS, raw);
		if (passengers == null) {
			passengers = intGroup(PAX, raw);
		}

		TravelClass travelClass = null;
		if (raw.toLowerCase(Locale.ROOT).contains("business class") || Pattern.compile("(?i)\\bbusiness\\b").matcher(raw).find()) {
			travelClass = TravelClass.BUSINESS;
		} else if (raw.toLowerCase(Locale.ROOT).contains("premium")) {
			travelClass = TravelClass.PREMIUM_ECONOMY;
		} else if (Pattern.compile("(?i)\\beconomy\\b").matcher(raw).find()) {
			travelClass = TravelClass.ECONOMY;
		}

		Integer maxStops = null;
		if (NON_STOP.matcher(raw).find()) {
			maxStops = 0;
		} else if (ONE_STOP.matcher(raw).find()) {
			maxStops = 1;
		}

		Integer maxBudget = parseBudget(raw);

		LocalDate depart = parseDate(raw, today);
		LocalDate ret = null;
		var returnMatcher = Pattern.compile(
				"(?i)return(?:ing)?\\s+(?:on\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\s+(\\d{4})")
				.matcher(raw);
		if (returnMatcher.find()) {
			ret = toDate(returnMatcher.group(1), returnMatcher.group(2), returnMatcher.group(3));
		}

		Double minHotel = null;
		if (mentionsHotel(raw)) {
			if (raw.toLowerCase(Locale.ROOT).contains("5 star")) {
				minHotel = 5.0;
			} else if (raw.toLowerCase(Locale.ROOT).contains("4 star")) {
				minHotel = 4.0;
			}
		}

		return new TripParseResult(
				source,
				dest,
				depart,
				ret,
				passengers,
				null,
				travelClass,
				maxBudget,
				minHotel,
				maxStops,
				"Parsed from your description (rules).");
	}

	static Integer parseBudget(String raw) {
		Matcher m = BUDGET.matcher(raw);
		if (!m.find()) {
			return null;
		}
		int amount = Integer.parseInt(m.group(1).replace(",", ""));
		String unit = m.group(2);
		if (unit != null) {
			String u = unit.toLowerCase(Locale.ROOT);
			if (u.startsWith("lakh") || u.startsWith("lac")) {
				amount *= 100_000;
			} else {
				amount *= 1000;
			}
		}
		return amount;
	}

	private static boolean mentionsHotel(String raw) {
		return Pattern.compile("(?i)hotel|accommodation|stay overnight|book a room").matcher(raw).find();
	}

	private static String city(String fragment) {
		if (fragment == null) {
			return null;
		}
		String cleaned = fragment.replaceAll("(?i)book a flight for.*", "")
				.replaceAll("(?i)\\d+\\s+adults?", "")
				.trim();
		return TravelCatalog.find(cleaned).map(TravelCatalog.City::name).orElse(null);
	}

	private static Integer intGroup(Pattern p, String raw) {
		Matcher m = p.matcher(raw);
		if (m.find()) {
			return Integer.parseInt(m.group(1));
		}
		return null;
	}

	private static LocalDate parseDate(String raw, LocalDate today) {
		Matcher m = DATE.matcher(raw);
		if (m.find()) {
			return toDate(m.group(1), m.group(2), m.group(3));
		}
		return today != null ? today.plusDays(14) : null;
	}

	private static LocalDate toDate(String day, String month, String year) {
		int d = Integer.parseInt(day);
		int y = Integer.parseInt(year);
		Month mon = parseMonth(month);
		if (mon == null) {
			return null;
		}
		return LocalDate.of(y, mon, Math.min(d, mon.length(false)));
	}

	private static Month parseMonth(String token) {
		if (token == null || token.isBlank()) {
			return null;
		}
		String key = token.toLowerCase(Locale.ROOT).substring(0, Math.min(3, token.length()));
		return switch (key) {
			case "jan" -> Month.JANUARY;
			case "feb" -> Month.FEBRUARY;
			case "mar" -> Month.MARCH;
			case "apr" -> Month.APRIL;
			case "may" -> Month.MAY;
			case "jun" -> Month.JUNE;
			case "jul" -> Month.JULY;
			case "aug" -> Month.AUGUST;
			case "sep" -> Month.SEPTEMBER;
			case "oct" -> Month.OCTOBER;
			case "nov" -> Month.NOVEMBER;
			case "dec" -> Month.DECEMBER;
			default -> null;
		};
	}

	static TripParseResult merge(TripParseResult llm, TripParseResult rules) {
		if (llm == null) {
			return rules;
		}
		if (rules == null) {
			return llm;
		}
		return new TripParseResult(
				coalesce(llm.sourceCity(), rules.sourceCity()),
				coalesce(llm.destinationCity(), rules.destinationCity()),
				coalesce(llm.departureDate(), rules.departureDate()),
				coalesce(llm.returnDate(), rules.returnDate()),
				llm.passengers() != null ? llm.passengers() : rules.passengers(),
				llm.rooms() != null ? llm.rooms() : rules.rooms(),
				llm.travelClass() != null ? llm.travelClass() : rules.travelClass(),
				llm.maxBudgetInr() != null ? llm.maxBudgetInr() : rules.maxBudgetInr(),
				llm.minHotelRating() != null ? llm.minHotelRating() : rules.minHotelRating(),
				llm.maxStops() != null ? llm.maxStops() : rules.maxStops(),
				llm.summary() != null ? llm.summary() : rules.summary());
	}

	private static <T> T coalesce(T a, T b) {
		return a != null ? a : b;
	}

	private static Optional<RouteHint> routeFromTo(String naturalLanguage) {
		if (naturalLanguage == null || naturalLanguage.isBlank()) {
			return Optional.empty();
		}
		Matcher m = FROM_TO.matcher(naturalLanguage.trim());
		if (!m.find()) {
			return Optional.empty();
		}
		String from = city(m.group(1).trim());
		String to = city(m.group(2).trim());
		if (from == null || to == null) {
			return Optional.empty();
		}
		return Optional.of(new RouteHint(from, to));
	}

	private record RouteHint(String source, String destination) {
	}
}