package com.hs.travel_agent.llm;

import java.time.LocalDate;
import java.util.Locale;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.hs.travel_agent.api.dto.TravelStartRequest;
import com.hs.travel_agent.config.TravelLlmProperties;
import com.hs.travel_agent.domain.TravelCatalog;
import com.hs.travel_agent.domain.TravelClass;
import com.hs.travel_agent.domain.TravelRequirements;

import dev.langchain4j.model.chat.ChatModel;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
public class NaturalLanguageTravelParser {

	private static final String CITIES = TravelCatalog.cities().stream()
			.map(c -> c.name() + " (" + c.iata() + ")")
			.collect(Collectors.joining(", "));

	private final TravelLlmProperties llmProperties;
	private final JsonMapper jsonMapper;
	private final ChatModel chatModel;

	public NaturalLanguageTravelParser(
			TravelLlmProperties llmProperties,
			JsonMapper jsonMapper,
			@Autowired(required = false) ChatModel chatModel) {
		this.llmProperties = llmProperties;
		this.jsonMapper = jsonMapper;
		this.chatModel = chatModel;
	}

	public TripParseResult parseTrip(String naturalLanguage, LocalDate today) {
		if (!StringUtils.hasText(naturalLanguage)) {
			return null;
		}
		LocalDate ref = today != null ? today : LocalDate.now();
		TripParseResult rules = TripTextRules.parse(naturalLanguage, ref);
		if (llmActive()) {
			try {
				return TripTextRules.merge(parseTripWithLlm(naturalLanguage.trim(), ref), rules);
			} catch (RuntimeException ex) {
				// fall through to rules
			}
		}
		return rules;
	}

	public HotelParseResult parseHotelRequirements(String naturalLanguage, TravelRequirements tripContext) {
		if (!StringUtils.hasText(naturalLanguage)) {
			return null;
		}
		if (llmActive()) {
			try {
				return parseHotelRequirementsWithLlm(naturalLanguage.trim(), tripContext);
			} catch (RuntimeException ex) {
				// rules fallback
			}
		}
		return parseHotelRequirementsWithRules(naturalLanguage.trim());
	}

	public TravelStartRequest toStartRequest(TripParseResult parsed, String tripNotes) {
		if (parsed == null) {
			throw new IllegalArgumentException("Could not parse trip description");
		}
		LocalDate dep = parsed.departureDate() != null ? parsed.departureDate() : LocalDate.now().plusDays(14);
		LocalDate ret = parsed.returnDate();
		return new TravelStartRequest(
				tripNotes,
				requireCity(parsed.sourceCity(), "Bengaluru"),
				requireCity(parsed.destinationCity(), "Delhi"),
				dep,
				ret,
				parsed.passengers() != null ? parsed.passengers() : 2,
				parsed.rooms() != null ? parsed.rooms() : 1,
				parsed.travelClass() != null ? parsed.travelClass() : TravelClass.ECONOMY,
				parsed.maxBudgetInr(),
				parsed.maxStops());
	}

	public TravelRequirements mergeHotelPreferences(TravelRequirements current, HotelParseResult hotel) {
		if (hotel == null) {
			return current;
		}
		return new TravelRequirements(
				current.sourceCity(),
				current.destinationCity(),
				current.departureDate(),
				current.returnDate(),
				current.passengers(),
				current.rooms(),
				current.travelClass(),
				current.maxBudgetInr(),
				hotel.minHotelRating() != null ? hotel.minHotelRating() : current.minHotelRating(),
				hotel.maxBudgetInr() != null ? hotel.maxBudgetInr() : current.hotelMaxBudgetInr(),
				current.maxStops());
	}

	private boolean llmActive() {
		return llmProperties.enabled() && chatModel != null;
	}

	private static String requireCity(String city, String fallback) {
		String c = normalizeCity(city);
		if (c != null && TravelCatalog.find(c).isPresent()) {
			return TravelCatalog.find(c).orElseThrow().name();
		}
		return fallback;
	}

	private TripParseResult parseTripWithLlm(String text, LocalDate today) {
		String prompt = """
				You extract structured Indian domestic trip data. Reply with JSON only, no markdown.
				Allowed cities (use exact name): %s
				Bangalore means Bengaluru. maxBudgetInr is the total flight fare for all passengers combined.
				Do not set minHotelRating unless the user mentions hotels.
				Today's date: %s
				JSON schema:
				{"sourceCity":string|null,"destinationCity":string|null,"departureDate":"YYYY-MM-DD"|null,
				"returnDate":"YYYY-MM-DD"|null,"passengers":number|null,"rooms":number|null,
				"travelClass":"ECONOMY"|"PREMIUM_ECONOMY"|"BUSINESS"|null,
				"maxBudgetInr":number|null,"minHotelRating":number|null,"maxStops":number|null,"summary":string}
				User message:
				%s
				""".formatted(CITIES, today, text);
		String raw = chatModel.chat(prompt);
		JsonNode node = readJson(raw);
		return new TripParseResult(
				normalizeCity(textOrNull(node, "sourceCity")),
				normalizeCity(textOrNull(node, "destinationCity")),
				dateOrNull(node, "departureDate"),
				dateOrNull(node, "returnDate"),
				intOrNull(node, "passengers"),
				intOrNull(node, "rooms"),
				travelClassOrNull(node),
				intOrNull(node, "maxBudgetInr"),
				doubleOrNull(node, "minHotelRating"),
				intOrNull(node, "maxStops"),
				textOrNull(node, "summary"));
	}

	private HotelParseResult parseHotelRequirementsWithLlm(String text, TravelRequirements tripContext) {
		String dest = tripContext != null ? tripContext.destinationCity() : "destination";
		String prompt = """
				Extract hotel search preferences for a stay in %s, India. Reply JSON only.
				maxBudgetInr is total stay cost (all nights and rooms combined), not per night.
				Schema:
				{"minHotelRating":number|null,"maxBudgetInr":number|null,"rooms":number|null,
				"preferredHotelName":string|null,"roomTypeHint":string|null,"summary":string}
				User:
				%s
				""".formatted(dest, text);
		JsonNode node = readJson(chatModel.chat(prompt));
		return new HotelParseResult(
				doubleOrNull(node, "minHotelRating"),
				intOrNull(node, "maxBudgetInr"),
				textOrNull(node, "preferredHotelName"),
				textOrNull(node, "roomTypeHint"),
				"SEARCH",
				textOrNull(node, "summary"));
	}

	private HotelParseResult parseHotelRequirementsWithRules(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		Integer budget = TripTextRules.parseBudget(text);
		Double rating = null;
		if (lower.contains("4 star")) {
			rating = 4.0;
		}
		if (lower.contains("5 star")) {
			rating = 5.0;
		}
		return new HotelParseResult(rating, budget, null, null, "SEARCH", "Parsed with rules: " + text);
	}

	private JsonNode readJson(String raw) {
		try {
			return jsonMapper.readTree(LlmJsonExtractor.extractJsonObject(raw));
		} catch (Exception e) {
			throw new IllegalStateException("LLM returned invalid JSON", e);
		}
	}

	private static String textOrNull(JsonNode node, String field) {
		if (node == null || !node.has(field) || node.get(field).isNull()) {
			return null;
		}
		String t = node.get(field).asText();
		return t.isBlank() ? null : t.trim();
	}

	private static Integer intOrNull(JsonNode node, String field) {
		if (node == null || !node.has(field) || node.get(field).isNull()) {
			return null;
		}
		return node.get(field).asInt();
	}

	private static Double doubleOrNull(JsonNode node, String field) {
		if (node == null || !node.has(field) || node.get(field).isNull()) {
			return null;
		}
		return node.get(field).asDouble();
	}

	private static LocalDate dateOrNull(JsonNode node, String field) {
		String t = textOrNull(node, field);
		return t != null ? LocalDate.parse(t) : null;
	}

	private static TravelClass travelClassOrNull(JsonNode node) {
		String t = textOrNull(node, "travelClass");
		if (t == null) {
			return null;
		}
		return TravelClass.valueOf(t.toUpperCase(Locale.ROOT));
	}

	private static String normalizeCity(String city) {
		if (city == null || city.isBlank()) {
			return city;
		}
		return TravelCatalog.find(city).map(TravelCatalog.City::name).orElse(city.trim());
	}
}