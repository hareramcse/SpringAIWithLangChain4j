package com.hs.travel_agent.provider;

import java.util.List;

import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.TravelRequirements;

public interface FlightSearchProvider {

	List<FlightOption> search(TravelRequirements requirements);

	/** True when {@link #search} returns estimated fares (not live prices). */
	default boolean indicativeFaresOnly() {
		return false;
	}
}