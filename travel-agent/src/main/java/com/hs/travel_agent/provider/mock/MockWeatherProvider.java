package com.hs.travel_agent.provider.mock;

import java.math.BigDecimal;
import java.util.Locale;

import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.domain.WeatherForecast;
import com.hs.travel_agent.provider.WeatherProvider;

public class MockWeatherProvider implements WeatherProvider {

	@Override
	public WeatherForecast forecast(TravelRequirements requirements) {
		String dest = requirements.destinationCity() != null
				? requirements.destinationCity().trim()
				: "destination";
		String month = requirements.departureDate() != null
				? requirements.departureDate().getMonth().name().toLowerCase(Locale.ROOT)
				: "travel period";
		return new WeatherForecast(
				dest,
				"18°C – 28°C (typical for " + month + ")",
				"Partly cloudy with mild evenings",
				BigDecimal.valueOf(22),
				"Pack a light jacket for evenings; rain probability is moderate — keep an umbrella handy.");
	}
}