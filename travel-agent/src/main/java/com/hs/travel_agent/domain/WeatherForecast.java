package com.hs.travel_agent.domain;

import java.io.Serializable;
import java.math.BigDecimal;

public record WeatherForecast(
		String destination,
		String temperatureSummary,
		String conditions,
		BigDecimal rainProbabilityPercent,
		String advisory) implements Serializable {
}