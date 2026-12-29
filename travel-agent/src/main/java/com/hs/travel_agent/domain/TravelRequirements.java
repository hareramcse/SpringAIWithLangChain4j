package com.hs.travel_agent.domain;

import java.io.Serializable;
import java.time.LocalDate;

public record TravelRequirements(
		String sourceCity,
		String destinationCity,
		LocalDate departureDate,
		LocalDate returnDate,
		int passengers,
		int rooms,
		TravelClass travelClass,
		Integer maxBudgetInr,
		Double minHotelRating,
		Integer hotelMaxBudgetInr,
		Integer maxStops) implements Serializable {
}