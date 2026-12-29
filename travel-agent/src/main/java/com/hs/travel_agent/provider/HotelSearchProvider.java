package com.hs.travel_agent.provider;

import java.util.List;

import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.TravelRequirements;

public interface HotelSearchProvider {

	List<HotelOption> search(TravelRequirements requirements);
}