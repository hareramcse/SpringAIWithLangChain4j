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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.hs.travel_agent.config.TravelIntegrationsProperties;
import com.hs.travel_agent.domain.TravelCatalog;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.domain.WeatherForecast;
import com.hs.travel_agent.provider.WeatherProvider;

/**
 * Direct WeatherAPI.com HTTP (same data as TripMate {@code get_forecast} / {@code get_current_weather} MCP tools).
 */
public class WeatherApiComProvider implements WeatherProvider {

	private static final Logger log = LoggerFactory.getLogger(WeatherApiComProvider.class);
	private static final int MIN_FORECAST_DAYS = 1;
	private static final int MAX_FORECAST_DAYS = 14;
	private static final DateTimeFormatter DATE_LABEL =
			DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

	private final HttpClient httpClient = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(15))
			.build();
	private final JsonMapper jsonMapper;
	private final TravelIntegrationsProperties.WeatherApi config;

	public WeatherApiComProvider(JsonMapper jsonMapper, TravelIntegrationsProperties properties) {
		this.jsonMapper = jsonMapper;
		this.config = properties.weatherApi();
	}

	@Override
	public WeatherForecast forecast(TravelRequirements requirements) {
		String apiKey = WeatherApiKeys.normalize(config.apiKey());
		if (apiKey.isBlank()) {
			throw new IllegalStateException("WEATHER_API_KEY is not configured (WeatherAPI.com)");
		}
		String city = TravelCatalog.displayName(requirements.destinationCity());
		LocalDate depart = requirements.departureDate() != null
				? requirements.departureDate()
				: LocalDate.now().plusDays(7);
		LocalDate end = requirements.returnDate() != null ? requirements.returnDate() : depart;

		try {
			int requestDays = forecastDaysToRequest(depart, end);
			JsonNode data = fetchForecastJson(city, apiKey, requestDays);
			if (data.has("error")) {
				String msg = data.path("error").path("message").asText("WeatherAPI error");
				throw new IOException(msg);
			}
			String resolvedCity = data.path("location").path("name").asText(city);
			JsonNode days = data.path("forecast").path("forecastday");
			if (!days.isArray() || days.isEmpty()) {
				return currentFallback(city, depart, end, apiKey);
			}

			LocalDate firstDay = LocalDate.parse(days.get(0).path("date").asText());
			LocalDate lastDay = LocalDate.parse(days.get(days.size() - 1).path("date").asText());
			if (depart.isAfter(lastDay)) {
				return beyondHorizon(resolvedCity, depart, end, lastDay, requestDays);
			}

			LocalDate pick = depart.isBefore(firstDay) ? firstDay : depart;
			JsonNode day = dayOnOrNearest(days, pick);
			return toForecast(resolvedCity, depart, end, day);
		} catch (IOException | InterruptedException ex) {
			if (ex instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			throw new IllegalStateException(ex.getMessage(), ex);
		}
	}

	private JsonNode fetchForecastJson(String city, String apiKey, int days)
			throws IOException, InterruptedException {
		String url = apiBase() + "/forecast.json?q="
				+ URLEncoder.encode(city, StandardCharsets.UTF_8)
				+ "&days=" + days
				+ "&key=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8);
		return getJson(url, apiKey);
	}

	/** WeatherAPI returns today plus (days − 1) future dates; paid plans allow up to 14 days. */
	private static int forecastDaysToRequest(LocalDate depart, LocalDate end) {
		LocalDate today = LocalDate.now();
		long throughTrip = java.time.temporal.ChronoUnit.DAYS.between(today, end) + 1;
		long throughDepart = java.time.temporal.ChronoUnit.DAYS.between(today, depart) + 1;
		long needed = Math.max(throughDepart, throughTrip);
		if (needed < MIN_FORECAST_DAYS) {
			return MIN_FORECAST_DAYS;
		}
		return (int) Math.min(MAX_FORECAST_DAYS, needed);
	}

	private WeatherForecast currentFallback(String city, LocalDate depart, LocalDate end, String apiKey)
			throws IOException, InterruptedException {
		String url = apiBase() + "/current.json?q="
				+ URLEncoder.encode(city, StandardCharsets.UTF_8)
				+ "&key=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8);
		JsonNode data = getJson(url, apiKey);
		String name = data.path("location").path("name").asText(city);
		double temp = data.path("current").path("temp_c").asDouble(Double.NaN);
		String condition = data.path("current").path("condition").path("text").asText("—");
		String temps = depart.equals(end)
				? DATE_LABEL.format(depart) + ": " + formatTemp(temp)
				: formatTemp(temp) + " now at destination";
		return new WeatherForecast(
				name,
				depart,
				end,
				temps,
				condition,
				null,
				"3-day forecast unavailable; showing current conditions from WeatherAPI.com.");
	}

	private String apiBase() {
		String base = config.baseUrl();
		if (base == null || base.isBlank()) {
			return "https://api.weatherapi.com/v1";
		}
		return base.replaceAll("/$", "");
	}

	private JsonNode getJson(String url, String apiKeyForLog) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(url))
				.timeout(Duration.ofSeconds(30))
				.GET()
				.build();
		HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() == 401 || response.statusCode() == 403) {
			log.warn("WeatherAPI.com returned {}; key loaded as {}", response.statusCode(),
					WeatherApiKeys.maskForLog(apiKeyForLog));
			throw new IOException(
					"WeatherAPI.com rejected WEATHER_API_KEY. Use a key from https://www.weatherapi.com/my/ "
							+ "(same as TripMate).");
		}
		if (response.statusCode() >= 400) {
			throw new IOException("Weather HTTP " + response.statusCode() + ": " + response.body());
		}
		return jsonMapper.readTree(response.body());
	}

	private static WeatherForecast beyondHorizon(
			String city, LocalDate depart, LocalDate end, LocalDate lastDay, int daysRequested) {
		String range = depart.equals(end)
				? DATE_LABEL.format(depart)
				: DATE_LABEL.format(depart) + " – " + DATE_LABEL.format(end);
		long daysUntilDepart = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), depart);
		String advisory;
		if (daysUntilDepart > MAX_FORECAST_DAYS) {
			advisory = String.format(
					Locale.ROOT,
					"Departure is %d days away — WeatherAPI.com only forecasts up to %d days ahead. "
							+ "Check again within two weeks of travel.",
					daysUntilDepart,
					MAX_FORECAST_DAYS);
		} else {
			advisory = String.format(
					Locale.ROOT,
					"Forecast from WeatherAPI runs through %s (requested %d days). "
							+ "Your departure on %s is still outside that window on your API plan — try again closer to the date.",
					DATE_LABEL.format(lastDay),
					daysRequested,
					DATE_LABEL.format(depart));
		}
		return new WeatherForecast(
				city,
				depart,
				end,
				"Forecast not available for " + range,
				"WeatherAPI.com limit for your trip dates",
				null,
				advisory);
	}

	private static WeatherForecast toForecast(String city, LocalDate depart, LocalDate end, JsonNode dayNode) {
		JsonNode day = dayNode.path("day");
		double min = day.path("mintemp_c").asDouble();
		double max = day.path("maxtemp_c").asDouble();
		String condition = day.path("condition").path("text").asText("Variable");
		int rain = day.path("daily_chance_of_rain").asInt(0);
		LocalDate dayDate = LocalDate.parse(dayNode.path("date").asText());

		String temps = DATE_LABEL.format(dayDate) + ": " + String.format(Locale.ROOT, "%.0f°C – %.0f°C", min, max);
		BigDecimal rainPct = BigDecimal.valueOf(rain).setScale(0, RoundingMode.HALF_UP);
		String advisory = rain > 40
				? "Rain likely around your travel date — pack rain gear."
				: "Generally suitable weather for travel.";
		return new WeatherForecast(city, depart, end, temps, condition, rainPct, advisory);
	}

	private static JsonNode dayOnOrNearest(JsonNode days, LocalDate target) {
		JsonNode best = days.get(0);
		long bestDiff = Long.MAX_VALUE;
		for (JsonNode dayNode : days) {
			LocalDate d = LocalDate.parse(dayNode.path("date").asText());
			long diff = Math.abs(java.time.temporal.ChronoUnit.DAYS.between(target, d));
			if (d.equals(target)) {
				return dayNode;
			}
			if (diff < bestDiff) {
				bestDiff = diff;
				best = dayNode;
			}
		}
		return best;
	}

	private static String formatTemp(double temp) {
		if (Double.isNaN(temp)) {
			return "—";
		}
		return String.format(Locale.ROOT, "%.0f°C", temp);
	}
}