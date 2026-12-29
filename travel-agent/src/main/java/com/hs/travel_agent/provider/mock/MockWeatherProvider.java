package com.hs.travel_agent.provider.mock;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.hs.travel_agent.domain.TravelCatalog;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.domain.WeatherForecast;
import com.hs.travel_agent.provider.WeatherProvider;

/** Fixed seasonal placeholder for tests and {@code app.integrations.weather=mock}. */
public class MockWeatherProvider implements WeatherProvider {

	private static final DateTimeFormatter DATE_LABEL =
			DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

	@Override
	public WeatherForecast forecast(TravelRequirements requirements) {
		String dest = TravelCatalog.displayName(requirements.destinationCity());
		var depart = requirements.departureDate();
		var ret = requirements.returnDate();
		String month = depart != null
				? depart.getMonth().name().toLowerCase(Locale.ROOT)
				: "travel period";
		String dateHint = depart != null ? DATE_LABEL.format(depart) + ": " : "";
		return new WeatherForecast(
				dest,
				depart,
				ret,
				dateHint + "18°C – 28°C (typical for " + month + ")",
				"Partly cloudy with mild evenings",
				BigDecimal.valueOf(22),
				"Mock weather — set app.integrations.weather=weatherapi and WEATHER_API_KEY for live data.");
	}
}