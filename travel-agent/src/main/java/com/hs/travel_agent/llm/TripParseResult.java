package com.hs.travel_agent.llm;

import java.time.LocalDate;

import com.hs.travel_agent.domain.TravelClass;

public record TripParseResult(
		String sourceCity,
		String destinationCity,
		LocalDate departureDate,
		LocalDate returnDate,
		Integer passengers,
		Integer rooms,
		TravelClass travelClass,
		Integer maxBudgetInr,
		Double minHotelRating,
		Integer maxStops,
		String summary) {
}