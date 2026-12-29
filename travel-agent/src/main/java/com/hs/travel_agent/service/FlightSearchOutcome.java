package com.hs.travel_agent.service;

import java.util.List;

import com.hs.travel_agent.domain.FlightOption;

/** Result of flight search, including optional note when schedule-only indicative prices skip budget filter. */
public record FlightSearchOutcome(List<FlightOption> options, String indicativePriceNote) {

	public FlightSearchOutcome {
		options = options == null ? List.of() : List.copyOf(options);
	}

	public static FlightSearchOutcome of(List<FlightOption> options) {
		return new FlightSearchOutcome(options, null);
	}
}