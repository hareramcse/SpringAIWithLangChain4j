package com.hs.travel_agent.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.json.JsonMapper;
import com.hs.travel_agent.mcp.McpStreamableHttpClient;
import com.hs.travel_agent.provider.FlightSearchProvider;
import com.hs.travel_agent.provider.HotelSearchProvider;
import com.hs.travel_agent.provider.WeatherProvider;
import com.hs.travel_agent.provider.hasdata.HasDataHotelSearchProvider;
import com.hs.travel_agent.provider.mock.MockFlightSearchProvider;
import com.hs.travel_agent.provider.mock.MockHotelSearchProvider;
import com.hs.travel_agent.provider.mock.MockWeatherProvider;
import com.hs.travel_agent.provider.octotrip.OctoTripFlightSearchProvider;
import com.hs.travel_agent.provider.weather.OpenWeatherMapProvider;

@Configuration
@EnableConfigurationProperties(TravelIntegrationsProperties.class)
public class TravelProviderConfiguration {

	@Bean
	@ConditionalOnProperty(name = "app.integrations.flights", havingValue = "octotrip")
	FlightSearchProvider octoTripFlights(McpStreamableHttpClient mcp, TravelIntegrationsProperties properties) {
		return new OctoTripFlightSearchProvider(mcp, properties);
	}

	@Bean
	@ConditionalOnProperty(name = "app.integrations.flights", havingValue = "mock", matchIfMissing = true)
	FlightSearchProvider mockFlights() {
		return new MockFlightSearchProvider();
	}

	@Bean
	@ConditionalOnProperty(name = "app.integrations.hotels", havingValue = "hasdata")
	HotelSearchProvider hasDataHotels(McpStreamableHttpClient mcp, TravelIntegrationsProperties properties) {
		return new HasDataHotelSearchProvider(mcp, properties);
	}

	@Bean
	@ConditionalOnProperty(name = "app.integrations.hotels", havingValue = "mock", matchIfMissing = true)
	HotelSearchProvider mockHotels() {
		return new MockHotelSearchProvider();
	}

	@Bean
	@ConditionalOnProperty(name = "app.integrations.weather", havingValue = "openweather")
	WeatherProvider openWeather(JsonMapper jsonMapper, TravelIntegrationsProperties properties) {
		return new OpenWeatherMapProvider(jsonMapper, properties);
	}

	@Bean
	@ConditionalOnProperty(name = "app.integrations.weather", havingValue = "mock", matchIfMissing = true)
	WeatherProvider mockWeather() {
		return new MockWeatherProvider();
	}
}