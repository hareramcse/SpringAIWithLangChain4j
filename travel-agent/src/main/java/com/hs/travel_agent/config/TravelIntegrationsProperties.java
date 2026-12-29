package com.hs.travel_agent.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.hs.travel_agent.provider.weather.WeatherApiKeys;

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

	public static class Mcp {
		private String transport = "http";
		private String url;
		private String command = "python";
		private List<String> args = new ArrayList<>(List.of("-m", "aviationstack_mcp"));
		private Map<String, String> headers = new LinkedHashMap<>();
		private Map<String, String> env = new LinkedHashMap<>();
		/** AviationStack API key for stdio subprocess. */
		private String apiKey;

		public String transport() {
			return transport;
		}

		public void setTransport(String transport) {
			this.transport = transport;
		}

		public boolean isStdio() {
			return "stdio".equalsIgnoreCase(transport);
		}

		public String command() {
			return command;
		}

		public void setCommand(String command) {
			this.command = command;
		}

		public List<String> args() {
			return args;
		}

		public void setArgs(List<String> args) {
			this.args = args != null ? new ArrayList<>(args) : new ArrayList<>();
		}

		public Map<String, String> env() {
			return env;
		}

		public void setEnv(Map<String, String> env) {
			this.env = env != null ? new LinkedHashMap<>(env) : new LinkedHashMap<>();
		}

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

		public List<String> resolvedCommandLine() {
			var line = new ArrayList<String>();
			line.add(command);
			line.addAll(args);
			return line;
		}

		public Map<String, String> subprocessEnv() {
			var merged = new HashMap<>(env != null ? env : Map.<String, String>of());
			if (apiKey != null && !apiKey.isBlank()) {
				merged.put("AVIATIONSTACK_API_KEY", apiKey);
				merged.put("AVIATION_STACK_API_KEY", apiKey);
			}
			return merged;
		}

		public String clientNameForMcp() {
			return "travel-agent";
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