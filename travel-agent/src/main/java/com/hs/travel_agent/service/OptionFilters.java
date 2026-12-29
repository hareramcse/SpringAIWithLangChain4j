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
				.filter(f -> req.maxStops() == null || f.stops() <= req.maxStops())
				.filter(f -> req.maxBudgetInr() == null
						|| f.price().compareTo(java.math.BigDecimal.valueOf(req.maxBudgetInr())) <= 0)
				.sorted(Comparator.comparing(FlightOption::price))
				.toList();
	}

	static List<HotelOption> hotels(List<HotelOption> options, TravelRequirements req) {
		if (options == null || options.isEmpty()) {
			return List.of();
		}
		double minRating = req.minHotelRating() != null ? req.minHotelRating() : 0;
		return options.stream()
				.filter(h -> h.rating() >= minRating)
				.filter(h -> req.maxBudgetInr() == null
						|| h.totalAccommodationCost()
								.compareTo(java.math.BigDecimal.valueOf(req.maxBudgetInr())) <= 0)
				.sorted(Comparator.comparing(HotelOption::totalAccommodationCost))
				.toList();
	}
}