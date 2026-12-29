package com.hs.travel_agent.domain;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;

public record WeatherForecast(
		String destination,
		LocalDate forecastDate,
		LocalDate forecastEndDate,
		String temperatureSummary,
		String conditions,
		BigDecimal rainProbabilityPercent,
		String advisory) implements Serializable {
}