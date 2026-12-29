package com.hs.travel_agent.domain;

import java.io.Serializable;

public record BookingReferences(
		String flightBookingRef,
		String hotelBookingRef,
		boolean flightBooked,
		boolean hotelBooked) implements Serializable {
}