package com.hs.travel_agent.service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.domain.WeatherForecast;

public final class TravelAdvisor {

	private TravelAdvisor() {
	}

	public static String summarize(
			TravelRequirements req,
			WeatherForecast weather,
			List<FlightOption> flights,
			List<HotelOption> hotels) {
		StringBuilder sb = new StringBuilder();
		if (weather != null && weather.advisory() != null && !weather.advisory().isBlank()) {
			sb.append(weather.advisory()).append(' ');
		}
		if (flights != null && !flights.isEmpty()) {
			FlightOption cheapest = flights.stream().min(Comparator.comparing(FlightOption::price)).orElseThrow();
			FlightOption fewestStops = flights.stream()
					.min(Comparator.comparingInt(FlightOption::stops).thenComparing(FlightOption::price))
					.orElse(cheapest);
			sb.append(String.format(Locale.ROOT,
					"Cheapest: %s (%s). Fewest stops: %s (%s). ",
					cheapest.airlineName(),
					cheapest.flightId(),
					fewestStops.airlineName(),
					fewestStops.flightId()));
		}
		if (hotels != null && !hotels.isEmpty()) {
			HotelOption topRated = hotels.stream().max(Comparator.comparingDouble(HotelOption::rating)).orElseThrow();
			sb.append(String.format(Locale.ROOT, "Top-rated hotel: %s (%.1f★). ", topRated.hotelName(), topRated.rating()));
		}
		if (req != null && req.maxBudgetInr() != null) {
			sb.append(String.format(Locale.ROOT, "Budget cap: ₹%d per major line item. ", req.maxBudgetInr()));
		}
		return sb.toString().trim();
	}
}