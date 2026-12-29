package com.hs.travel_agent.domain;

import java.io.Serializable;
import java.math.BigDecimal;

public record HotelOption(
		String hotelId,
		String hotelName,
		String location,
		double rating,
		String roomType,
		BigDecimal pricePerNight,
		int nights,
		BigDecimal totalAccommodationCost,
		boolean available) implements Serializable {
}