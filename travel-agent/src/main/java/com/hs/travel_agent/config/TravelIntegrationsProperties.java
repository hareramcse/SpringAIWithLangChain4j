package com.hs.travel_agent.config;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.hs.travel_agent.provider.weather.WeatherApiKeys;

/**
 * External APIs for the four agents. Prefix: {@code app.integrations}.
 *
 * <p>{@code flights-mcp} holds Aviationstack REST settings ({@code url} + {@code api-key}).
 * {@code hotels-mcp} holds Tavily MCP HTTP ({@code url} + optional {@code headers}).
 */
@ConfigurationProperties(prefix = "app.integrations")
public class TravelIntegrationsProperties {

	public enum Backend {
		mock,
		aviationstack,
		tavily,
		weatherapi
	}

	private Backend flights = Backend.aviationstack;
	private Backend hotels = Backend.tavily;
	private Backend weather = Backend.weatherapi;

	private Mcp flightsMcp = new Mcp();
	private Mcp hotelsMcp = new Mcp();
	private WeatherApi weatherApi = new WeatherApi();

	public void setFlights(Backend flights) {
		this.flights = flights;
	}

	public void setHotels(Backend hotels) {
		this.hotels = hotels;
	}

	public void setWeather(Backend weather) {
		this.weather = weather;
	}

	public Mcp flightsMcp() {
		return flightsMcp;
	}

	public void setFlightsMcp(Mcp flightsMcp) {
		this.flightsMcp = flightsMcp;
	}

	public Mcp hotelsMcp() {
		return hotelsMcp;
	}

	public void setHotelsMcp(Mcp hotelsMcp) {
		this.hotelsMcp = hotelsMcp;
	}

	public WeatherApi weatherApi() {
		return weatherApi;
	}

	public void setWeatherApi(WeatherApi weatherApi) {
		this.weatherApi = weatherApi;
	}

	/** HTTP endpoint config shared by Aviationstack (REST) and Tavily (MCP). */
	public static class Mcp {
		private String url;
		private Map<String, String> headers = new LinkedHashMap<>();
		/** Aviationstack access key ({@code flights-mcp.api-key} in YAML). */
		private String apiKey;

		public String apiKey() {
			return apiKey;
		}

		public void setApiKey(String apiKey) {
			this.apiKey = apiKey;
		}

		public String url() {
			return url;
		}

		public void setUrl(String url) {
			this.url = url;
		}

		public Map<String, String> headers() {
			return headers;
		}

		public void setHeaders(Map<String, String> headers) {
			this.headers = headers != null ? new LinkedHashMap<>(headers) : new LinkedHashMap<>();
		}

		public Map<String, String> headersOrEmpty() {
			return headers != null ? Map.copyOf(headers) : Map.of();
		}
	}

	public static class WeatherApi {
		private String baseUrl = "https://api.weatherapi.com/v1";
		private String apiKey = "";

		public String baseUrl() {
			return baseUrl;
		}

		public void setBaseUrl(String baseUrl) {
			this.baseUrl = baseUrl;
		}

		public String apiKey() {
			return apiKey;
		}

		public void setApiKey(String apiKey) {
			this.apiKey = WeatherApiKeys.normalize(apiKey);
		}
	}
}