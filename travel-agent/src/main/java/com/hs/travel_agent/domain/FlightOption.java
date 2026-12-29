package com.hs.travel_agent.domain;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record FlightOption(
		String flightId,
		String airlineName,
		String flightNumber,
		String source,
		String destination,
		LocalDateTime departureTime,
		LocalDateTime arrivalTime,
		String duration,
		BigDecimal price,
		int stops) implements Serializable {
}