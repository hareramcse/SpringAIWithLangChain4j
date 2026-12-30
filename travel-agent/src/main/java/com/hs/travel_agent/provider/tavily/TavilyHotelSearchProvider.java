package com.hs.travel_agent.provider.tavily;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.hs.travel_agent.service.HotelOptionSupport;

import tools.jackson.databind.JsonNode;
import com.hs.travel_agent.config.TravelIntegrationsProperties;
import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.mcp.McpHttpClient;
import com.hs.travel_agent.provider.HotelSearchProvider;

/**
 * Hotel discovery via Tavily MCP (HTTP), same endpoint as TripMate {@code mcp.tavily.com}.
 */
public class TavilyHotelSearchProvider implements HotelSearchProvider {

	private static final String TOOL_SEARCH = "tavily_search";

	private final McpHttpClient mcp;
	private final String endpointUrl;

	public TavilyHotelSearchProvider(McpHttpClient mcp, TravelIntegrationsProperties properties) {
		this.mcp = mcp;
		this.endpointUrl = properties.hotelsMcp().url();
	}

	@Override
	public List<HotelOption> search(TravelRequirements requirements) {
		int nights = nights(requirements);
		String city = requirements.destinationCity();
		String query = "Best hotels in "
				+ city
				+ " for "
				+ nights
				+ " night stay check-in "
				+ requirements.departureDate();

		Map<String, Object> args = new HashMap<>();
		args.put("query", query);
		args.put("max_results", 10);
		args.put("search_depth", "basic");

		if (endpointUrl == null || endpointUrl.isBlank()) {
			throw new IllegalStateException("Set app.integrations.hotels-mcp.url (Tavily MCP URL with API key)");
		}
		JsonNode payload = mcp.callTool(endpointUrl, TOOL_SEARCH, args);
		JsonNode results = payload.path("results");
		if (!results.isArray() || results.isEmpty()) {
			results = payload.isArray() ? payload : payload.path("data");
		}
		if (!results.isArray() || results.isEmpty()) {
			throw new IllegalStateException("No hotels returned from Tavily MCP for " + city);
		}

		List<HotelOption> options = new ArrayList<>();
		int index = 0;
		for (JsonNode row : results) {
			options.add(mapRow(row, city, nights, requirements.rooms(), index++));
			if (options.size() >= 10) {
				break;
			}
		}
		return options;
	}

	static HotelOption mapRow(JsonNode row, String city, int nights, int rooms, int index) {
		String snippet = firstText(row, "content", "description");
		String title = resolveHotelName(row, snippet, index);
		String id = UUID.nameUUIDFromBytes((title + index).getBytes()).toString().substring(0, 8);
		String loc = snippet == null || snippet.isBlank() ? city : city + " — " + truncate(snippet, 80);
		double rating = HotelOptionSupport.parseStarRating(title, snippet);

		BigDecimal nightly = BigDecimal.valueOf(3200 + index * 450L).setScale(2, RoundingMode.HALF_UP);
		BigDecimal total = nightly
				.multiply(BigDecimal.valueOf((long) nights * Math.max(1, rooms)))
				.setScale(2, RoundingMode.HALF_UP);

		return new HotelOption(
				"HTL-" + id,
				title,
				loc,
				rating,
				"Standard",
				nightly,
				nights,
				total,
				true).withResolvedName("Hotel " + (index + 1));
	}

	private static int nights(TravelRequirements requirements) {
		if (requirements.departureDate() == null || requirements.returnDate() == null) {
			return 1;
		}
		return (int) Math.max(1, ChronoUnit.DAYS.between(requirements.departureDate(), requirements.returnDate()));
	}

	private static String truncate(String value, int max) {
		if (value.length() <= max) {
			return value;
		}
		return value.substring(0, max).trim() + "…";
	}

	static String resolveHotelName(JsonNode row, String snippet, int index) {
		String fromFields = firstNonBlank(firstText(row, "title", "name"));
		if (fromFields != null) {
			return fromFields;
		}
		String fromUrl = nameFromUrl(firstText(row, "url"));
		if (fromUrl != null) {
			return fromUrl;
		}
		String fromSnippet = hotelNameFromSnippet(snippet);
		if (fromSnippet != null) {
			return fromSnippet;
		}
		return "Hotel " + (index + 1);
	}

	private static String firstText(JsonNode row, String... fields) {
		for (String field : fields) {
			JsonNode node = row.get(field);
			if (node != null && !node.isNull() && node.isValueNode()) {
				String text = node.asText().trim();
				if (!text.isBlank() && !"null".equalsIgnoreCase(text)) {
					return text;
				}
			}
		}
		return null;
	}

	private static String firstNonBlank(String... values) {
		if (values == null) {
			return null;
		}
		for (String value : values) {
			if (value != null && !value.isBlank()) {
				return value.trim();
			}
		}
		return null;
	}

	private static String nameFromUrl(String url) {
		if (url == null || url.isBlank()) {
			return null;
		}
		try {
			URI uri = URI.create(url.trim());
			String path = uri.getPath();
			if (path == null || path.isBlank()) {
				return null;
			}
			String[] segments = path.split("/");
			for (int i = segments.length - 1; i >= 0; i--) {
				String segment = segments[i].trim();
				if (segment.length() < 3) {
					continue;
				}
				String lower = segment.toLowerCase(Locale.ROOT);
				if (lower.matches("hotel|hotels|property|stay|en|in|us|www|index\\.html?")) {
					continue;
				}
				String slug = segment.replaceAll("(?i)\\.(html?|php|aspx)$", "");
				if (slug.isBlank()) {
					continue;
				}
				return humanizeSlug(slug);
			}
		} catch (IllegalArgumentException ignored) {
			return null;
		}
		return null;
	}

	private static String humanizeSlug(String slug) {
		return Stream.of(slug.replace('-', ' ').replace('_', ' ').split("\\s+"))
				.filter(part -> !part.isBlank())
				.map(part -> part.substring(0, 1).toUpperCase(Locale.ROOT) + part.substring(1).toLowerCase(Locale.ROOT))
				.collect(Collectors.joining(" "));
	}

	private static String hotelNameFromSnippet(String snippet) {
		if (snippet == null || snippet.isBlank()) {
			return null;
		}
		String line = snippet.lines().findFirst().orElse(snippet).trim();
		int cut = indexOfAny(line, '.', '|', '–');
		if (cut > 0 && cut < 80) {
			line = line.substring(0, cut).trim();
		}
		if (line.length() > 80) {
			line = line.substring(0, 80).trim();
		}
		if (line.length() < 4) {
			return null;
		}
		return line;
	}

	private static int indexOfAny(String value, char... chars) {
		int best = -1;
		for (char c : chars) {
			int idx = value.indexOf(c);
			if (idx >= 0 && (best < 0 || idx < best)) {
				best = idx;
			}
		}
		return best;
	}
}