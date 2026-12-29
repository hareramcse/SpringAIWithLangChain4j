package com.hs.travel_agent.provider;

import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.domain.WeatherForecast;

public interface WeatherProvider {

	WeatherForecast forecast(TravelRequirements requirements);
}