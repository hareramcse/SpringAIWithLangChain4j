package com.hs.travel_agent.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.json.JsonMapper;
import com.hs.travel_agent.mcp.McpHttpClient;
import com.hs.travel_agent.provider.FlightSearchProvider;
import com.hs.travel_agent.provider.HotelSearchProvider;
import com.hs.travel_agent.provider.WeatherProvider;
import com.hs.travel_agent.provider.aviationstack.AviationStackFlightSearchProvider;
import com.hs.travel_agent.provider.mock.MockFlightSearchProvider;
import com.hs.travel_agent.provider.mock.MockHotelSearchProvider;
import com.hs.travel_agent.provider.mock.MockWeatherProvider;
import com.hs.travel_agent.provider.tavily.TavilyHotelSearchProvider;
import com.hs.travel_agent.provider.weather.WeatherApiComProvider;

/** Picks mock vs live backends from {@code app.integrations.*} — see LEARNING.md. */
@Configuration
@EnableConfigurationProperties(TravelIntegrationsProperties.class)
public class TravelProviderConfiguration {

	@Bean
	@ConditionalOnProperty(name = "app.integrations.flights", havingValue = "aviationstack")
	FlightSearchProvider aviationStackFlights(JsonMapper jsonMapper, TravelIntegrationsProperties properties) {
		return new AviationStackFlightSearchProvider(jsonMapper, properties);
	}

	@Bean
	@ConditionalOnProperty(name = "app.integrations.flights", havingValue = "mock", matchIfMissing = true)
	FlightSearchProvider mockFlights() {
		return new MockFlightSearchProvider();
	}

	@Bean
	@ConditionalOnProperty(name = "app.integrations.hotels", havingValue = "tavily")
	HotelSearchProvider tavilyHotels(McpHttpClient mcp, TravelIntegrationsProperties properties) {
		return new TavilyHotelSearchProvider(mcp, properties);
	}

	@Bean
	@ConditionalOnProperty(name = "app.integrations.hotels", havingValue = "mock", matchIfMissing = true)
	HotelSearchProvider defaultMockHotels() {
		return new MockHotelSearchProvider();
	}

	@Bean
	@ConditionalOnProperty(name = "app.integrations.weather", havingValue = "weatherapi")
	WeatherProvider weatherApiCom(JsonMapper jsonMapper, TravelIntegrationsProperties properties) {
		return new WeatherApiComProvider(jsonMapper, properties);
	}

	@Bean
	@ConditionalOnProperty(name = "app.integrations.weather", havingValue = "mock", matchIfMissing = true)
	WeatherProvider defaultMockWeather() {
		return new MockWeatherProvider();
	}
}