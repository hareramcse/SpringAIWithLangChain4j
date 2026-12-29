package com.hs.travel_agent.provider.mock;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.provider.TravelBookingProvider;

@Component
public class MockTravelBookingProvider implements TravelBookingProvider {

	@Override
	public String bookFlight(FlightOption flight, int passengers) {
		if (flight == null) {
			throw new IllegalArgumentException("Flight is required");
		}
		return "FLT-BK-" + shortId();
	}

	@Override
	public String bookHotel(HotelOption hotel, int guests) {
		if (hotel == null || !hotel.available()) {
			throw new IllegalStateException("Hotel not available");
		}
		return "HTL-BK-" + shortId();
	}

	private static String shortId() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
	}
}