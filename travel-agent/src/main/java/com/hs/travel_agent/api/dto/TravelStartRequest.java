package com.hs.travel_agent.api.dto;

import java.time.LocalDate;

import com.hs.travel_agent.domain.TravelClass;

/** Internal snapshot after NL parsing or a structured test/API handoff. */
public record TravelStartRequest(
		String tripNotes,
		String sourceCity,
		String destinationCity,
		LocalDate departureDate,
		LocalDate returnDate,
		int passengers,
		int rooms,
		TravelClass travelClass,
		Integer maxBudgetInr,
		Double minHotelRating,
		Integer maxStops) {
}