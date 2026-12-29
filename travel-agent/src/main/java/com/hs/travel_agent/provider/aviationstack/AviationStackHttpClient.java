package com.hs.travel_agent.provider.aviationstack;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

/**
 * Aviationstack REST API — same endpoints the {@code aviationstack_mcp} package calls.
 */
final class AviationStackHttpClient {

	private static final String DEFAULT_BASE = "https://api.aviationstack.com/v1";

	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
	private final JsonMapper jsonMapper;
	private final String baseUrl;

	AviationStackHttpClient(JsonMapper jsonMapper, String baseUrl) {
		this.jsonMapper = jsonMapper;
		this.baseUrl = baseUrl != null && !baseUrl.isBlank() ? baseUrl.replaceAll("/$", "") : DEFAULT_BASE;
	}

	ArrayNode futureDepartures(String depIata, LocalDate date, int sampleSize, String apiKey)
			throws IOException, InterruptedException {
		Map<String, String> params = new LinkedHashMap<>();
		params.put("iataCode", depIata);
		params.put("type", "departure");
		params.put("date", date.toString());
		JsonNode data = get("flightsFuture", params, apiKey).path("data");
		return mapFutureRows(sample(data, sampleSize));
	}

	ArrayNode historicalRoute(String depIata, String arrIata, LocalDate date, int sampleSize, String apiKey)
			throws IOException, InterruptedException {
		Map<String, String> params = new LinkedHashMap<>();
		params.put("flight_date", date.toString());
		params.put("dep_iata", depIata);
		params.put("arr_iata", arrIata);
		params.put("limit", "100");
		JsonNode data = get("flights", params, apiKey).path("data");
		return mapHistoricalRows(sample(data, sampleSize));
	}

	/** Real-time route (typically available on free plans when future/historical are not). */
	ArrayNode liveRoute(String depIata, String arrIata, int sampleSize, String apiKey)
			throws IOException, InterruptedException {
		Map<String, String> params = new LinkedHashMap<>();
		params.put("dep_iata", depIata);
		params.put("arr_iata", arrIata);
		params.put("limit", "100");
		JsonNode data = get("flights", params, apiKey).path("data");
		return mapHistoricalRows(sample(data, sampleSize));
	}

	private JsonNode get(String endpoint, Map<String, String> params, String apiKey)
			throws IOException, InterruptedException {
		var query = new StringBuilder("access_key=").append(URLEncoder.encode(apiKey, StandardCharsets.UTF_8));
		for (var e : params.entrySet()) {
			query.append("&")
					.append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8))
					.append("=")
					.append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
		}
		String url = baseUrl + "/" + endpoint + "?" + query;
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(url))
				.timeout(Duration.ofSeconds(30))
				.GET()
				.build();
		HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
		JsonNode body = jsonMapper.readTree(response.body());
		if (body.has("error")) {
			JsonNode err = body.get("error");
			throw new IOException(err.path("message").asText("Aviationstack API error"));
		}
		if (response.statusCode() >= 400) {
			throw new IOException("Aviationstack HTTP " + response.statusCode());
		}
		return body;
	}

	private static List<JsonNode> sample(JsonNode data, int count) {
		if (!data.isArray() || data.isEmpty()) {
			return List.of();
		}
		List<JsonNode> all = new ArrayList<>();
		data.forEach(all::add);
		int n = Math.min(count, all.size());
		if (n == all.size()) {
			return all;
		}
		var copy = new ArrayList<>(all);
		var picked = new ArrayList<JsonNode>(n);
		for (int i = 0; i < n; i++) {
			int idx = ThreadLocalRandom.current().nextInt(copy.size());
			picked.add(copy.remove(idx));
		}
		return picked;
	}

	private ArrayNode mapFutureRows(List<JsonNode> flights) {
		ArrayNode arr = jsonMapper.createArrayNode();
		for (JsonNode flight : flights) {
			var row = jsonMapper.createObjectNode();
			row.put("airline", text(flight, "airline", "name"));
			row.put("flight_number", text(flight, "flight", "iataNumber"));
			row.put("departure_scheduled_time", text(flight, "departure", "scheduledTime"));
			row.put("arrival_scheduled_time", text(flight, "arrival", "scheduledTime"));
			row.put("arrival_airport_code", text(flight, "arrival", "iataCode"));
			arr.add(row);
		}
		return arr;
	}

	private ArrayNode mapHistoricalRows(List<JsonNode> flights) {
		ArrayNode arr = jsonMapper.createArrayNode();
		for (JsonNode flight : flights) {
			var row = jsonMapper.createObjectNode();
			row.put("airline", text(flight, "airline", "name"));
			row.put("flight_number", text(flight, "flight", "iata"));
			row.put("departure_time", text(flight, "departure", "scheduled"));
			row.put("arrival_time", text(flight, "arrival", "scheduled"));
			row.put("arrival_airport", text(flight, "arrival", "airport"));
			arr.add(row);
		}
		return arr;
	}

	private static String text(JsonNode node, String object, String field) {
		JsonNode parent = node.get(object);
		if (parent == null || parent.isMissingNode()) {
			return null;
		}
		JsonNode v = parent.get(field);
		return v != null && !v.isNull() ? v.asText() : null;
	}
}