package com.hs.travel_agent.config;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.integrations")
public class TravelIntegrationsProperties {

	public enum Backend {
		mock,
		octotrip,
		hasdata,
		openweather
	}

	private Backend flights = Backend.mock;
	private Backend hotels = Backend.mock;
	private Backend weather = Backend.mock;

	private Mcp flightsMcp = new Mcp("https://mcp.octotrip.app/flights/mcp", Map.of());
	private Mcp hotelsMcp = new Mcp("https://mcp.hasdata.com/mcp?apis=booking", Map.of());

	private WeatherApi weatherApi = new WeatherApi();

	public Backend flights() {
		return flights;
	}

	public void setFlights(Backend flights) {
		this.flights = flights;
	}

	public Backend hotels() {
		return hotels;
	}

	public void setHotels(Backend hotels) {
		this.hotels = hotels;
	}

	public Backend weather() {
		return weather;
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

	public record Mcp(String url, Map<String, String> headers) {
		public Mcp {
			headers = headers != null ? Map.copyOf(headers) : Map.of();
		}

		public Mcp() {
			this(null, new LinkedHashMap<>());
		}

		public Map<String, String> headersOrEmpty() {
			return headers != null ? headers : Map.of();
		}
	}

	public static class WeatherApi {
		private String baseUrl = "https://api.openweathermap.org";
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
			this.apiKey = apiKey;
		}
	}
}