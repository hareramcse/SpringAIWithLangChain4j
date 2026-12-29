package com.hs.travel_agent.provider.weather;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.hs.travel_agent.config.TravelIntegrationsProperties;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.domain.WeatherForecast;
import com.hs.travel_agent.provider.WeatherProvider;

public class OpenWeatherMapProvider implements WeatherProvider {

	private final HttpClient httpClient = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(15))
			.build();
	private final JsonMapper jsonMapper;
	private final TravelIntegrationsProperties.WeatherApi config;

	public OpenWeatherMapProvider(JsonMapper jsonMapper, TravelIntegrationsProperties properties) {
		this.jsonMapper = jsonMapper;
		this.config = properties.weatherApi();
	}

	@Override
	public WeatherForecast forecast(TravelRequirements requirements) {
		String apiKey = config.apiKey();
		if (apiKey == null || apiKey.isBlank()) {
			throw new IllegalStateException("WEATHER_API_KEY is not configured");
		}
		String city = requirements.destinationCity();
		try {
			double[] latLon = geocode(city, apiKey);
			JsonNode forecast = fetchForecast(latLon[0], latLon[1], apiKey);
			return summarize(city, requirements.departureDate(), requirements.returnDate(), forecast);
		} catch (IOException | InterruptedException ex) {
			if (ex instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			throw new IllegalStateException("Weather API call failed: " + ex.getMessage(), ex);
		}
	}

	private double[] geocode(String city, String apiKey) throws IOException, InterruptedException {
		String url = config.baseUrl() + "/geo/1.0/direct?q="
				+ URLEncoder.encode(city, StandardCharsets.UTF_8)
				+ "&limit=1&appid=" + apiKey;
		JsonNode arr = getJson(url);
		if (!arr.isArray() || arr.isEmpty()) {
			throw new IllegalStateException("City not found for weather: " + city);
		}
		JsonNode first = arr.get(0);
		return new double[] { first.get("lat").asDouble(), first.get("lon").asDouble() };
	}

	private JsonNode fetchForecast(double lat, double lon, String apiKey) throws IOException, InterruptedException {
		String url = config.baseUrl() + "/data/2.5/forecast?lat=" + lat + "&lon=" + lon
				+ "&units=metric&appid=" + apiKey;
		return getJson(url);
	}

	private JsonNode getJson(String url) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(url))
				.timeout(Duration.ofSeconds(30))
				.GET()
				.build();
		HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() >= 400) {
			throw new IOException("Weather HTTP " + response.statusCode() + ": " + response.body());
		}
		return jsonMapper.readTree(response.body());
	}

	private static WeatherForecast summarize(
			String city,
			LocalDate depart,
			LocalDate ret,
			JsonNode forecast) {
		JsonNode list = forecast.get("list");
		double min = Double.MAX_VALUE;
		double max = -Double.MAX_VALUE;
		double popSum = 0;
		int popCount = 0;
		String condition = "Variable";
		LocalDate end = ret != null ? ret : depart;

		if (list != null && list.isArray()) {
			for (JsonNode item : list) {
				long epoch = item.path("dt").asLong();
				LocalDate day = Instant.ofEpochSecond(epoch).atZone(ZoneOffset.UTC).toLocalDate();
				if (depart != null && (day.isBefore(depart) || day.isAfter(end))) {
					continue;
				}
				JsonNode main = item.get("main");
				if (main != null) {
					min = Math.min(min, main.path("temp_min").asDouble(min));
					max = Math.max(max, main.path("temp_max").asDouble(max));
				}
				popSum += item.path("pop").asDouble(0) * 100;
				popCount++;
				if (condition.equals("Variable") && item.has("weather") && item.get("weather").isArray()
						&& !item.get("weather").isEmpty()) {
					condition = item.get("weather").get(0).path("description").asText("Variable");
				}
			}
		}
		if (min == Double.MAX_VALUE) {
			min = 20;
			max = 28;
		}
		BigDecimal rain = popCount > 0
				? BigDecimal.valueOf(popSum / popCount).setScale(0, RoundingMode.HALF_UP)
				: BigDecimal.valueOf(15);
		String temps = String.format(Locale.ROOT, "%.0f°C – %.0f°C", min, max);
		String advisory = rain.doubleValue() > 40
				? "Rain likely during the trip — pack rain gear."
				: "Generally suitable weather for travel.";
		return new WeatherForecast(city, temps, condition, rain, advisory);
	}
}