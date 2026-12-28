package com.hs.spring_ai_tool.tools;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;

@Component
public class WeatherTool {

	private static final Logger log = LoggerFactory.getLogger(WeatherTool.class);

	private final RestClient restClient;
	private final String weatherApiKey;

	public WeatherTool(@Value("${app.weather.api-key}") String weatherApiKey) {
		this.weatherApiKey = weatherApiKey;
		this.restClient = RestClient.builder()
				.baseUrl("http://api.weatherapi.com/v1")
				.build();
	}

	@Tool("Get current weather for a city.")
	public String getWeather(@P("City name to look up") String city) {
		log.info("Fetching weather for city: {}", city);
		try {
			Map<String, Object> response = restClient.get()
					.uri(builder -> builder
							.path("/current.json")
							.queryParam("key", weatherApiKey)
							.queryParam("q", city)
							.build())
					.retrieve()
					.body(new ParameterizedTypeReference<>() {});
			if (response == null) {
				return "No weather data returned for " + city;
			}
			return response.toString();
		}
		catch (RestClientException e) {
			log.warn("Weather API call failed for {}: {}", city, e.getMessage());
			return "Could not fetch weather for " + city + ": " + e.getMessage();
		}
	}

}