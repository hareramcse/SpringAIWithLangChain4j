package com.hs.travel_agent.service;

import java.util.Comparator;
import java.util.List;

import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.TravelRequirements;

final class OptionFilters {

	private OptionFilters() {
	}

	static List<FlightOption> flights(List<FlightOption> options, TravelRequirements req) {
		if (options == null || options.isEmpty()) {
			return List.of();
		}
		return options.stream()
				.filter(f -> matchesStops(f, req))
				.filter(f -> matchesBudget(f, req))
				.sorted(Comparator.comparing(FlightOption::price))
				.toList();
	}

	/** Same as {@link #flights} but ignores max budget (for schedule APIs with indicative fares only). */
	static List<FlightOption> flightsIgnoringBudget(List<FlightOption> options, TravelRequirements req) {
		if (options == null || options.isEmpty()) {
			return List.of();
		}
		return options.stream()
				.filter(f -> matchesStops(f, req))
				.sorted(Comparator.comparing(FlightOption::price))
				.toList();
	}

	private static boolean matchesStops(FlightOption f, TravelRequirements req) {
		return req.maxStops() == null || f.stops() <= req.maxStops();
	}

	private static boolean matchesBudget(FlightOption f, TravelRequirements req) {
		return req.maxBudgetInr() == null
				|| f.price().compareTo(java.math.BigDecimal.valueOf(req.maxBudgetInr())) <= 0;
	}

	static List<HotelOption> hotels(List<HotelOption> options, TravelRequirements req) {
		if (options == null || options.isEmpty()) {
			return List.of();
		}
		double minRating = req.minHotelRating() != null ? req.minHotelRating() : 0;
		Integer hotelCap = req.hotelMaxBudgetInr();
		return options.stream()
				.filter(h -> h.rating() >= minRating)
				.filter(h -> hotelCap == null
						|| h.totalAccommodationCost()
								.compareTo(java.math.BigDecimal.valueOf(hotelCap)) <= 0)
				.sorted(Comparator.comparing(HotelOption::totalAccommodationCost))
				.toList();
	}
}