package com.hs.travel_agent.provider;

import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.HotelOption;

public interface TravelBookingProvider {

	String bookFlight(FlightOption flight, int passengers);

	String bookHotel(HotelOption hotel, int guests);
}