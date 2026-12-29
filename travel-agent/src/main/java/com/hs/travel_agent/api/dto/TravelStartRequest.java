package com.hs.travel_agent.api.dto;

import java.time.LocalDate;

import com.hs.travel_agent.domain.TravelClass;

/**
 * Either set {@code tripNotes} (natural language — recommended) or all structured route fields.
 */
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
		Integer maxStops) {
}