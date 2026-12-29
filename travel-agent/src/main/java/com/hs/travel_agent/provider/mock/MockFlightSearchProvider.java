package com.hs.travel_agent.provider.mock;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.TravelClass;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.provider.FlightSearchProvider;

public class MockFlightSearchProvider implements FlightSearchProvider {

	@Override
	public List<FlightOption> search(TravelRequirements requirements) {
		String source = normalize(requirements.sourceCity());
		String dest = normalize(requirements.destinationCity());
		LocalDate depart = requirements.departureDate();
		if (depart == null) {
			return List.of();
		}
		BigDecimal classMultiplier = classMultiplier(requirements.travelClass());
		int pax = Math.max(1, requirements.passengers());

		List<FlightOption> options = new ArrayList<>();
		options.add(option("FLT-101", "IndiGo", "6E-511", source, dest, depart, 6, 0, bd(4200), classMultiplier, pax, 0));
		options.add(option("FLT-102", "Air India", "AI-802", source, dest, depart, 8, 30, bd(5600), classMultiplier, pax, 0));
		options.add(option("FLT-103", "SpiceJet", "SG-871", source, dest, depart, 14, 15, bd(3900), classMultiplier, pax, 1));
		options.add(option("FLT-104", "Vistara", "UK-821", source, dest, depart, 18, 45, bd(6100), classMultiplier, pax, 0));
		return options;
	}

	private static FlightOption option(
			String id,
			String airline,
			String number,
			String source,
			String dest,
			LocalDate date,
			int depHour,
			int depMin,
			BigDecimal basePrice,
			BigDecimal classMultiplier,
			int pax,
			int stops) {
		LocalDateTime departure = LocalDateTime.of(date, LocalTime.of(depHour, depMin));
		int durationHours = stops == 0 ? 2 : 4;
		LocalDateTime arrival = departure.plusHours(durationHours).plusMinutes(15);
		BigDecimal price = basePrice.multiply(classMultiplier).multiply(BigDecimal.valueOf(pax))
				.setScale(2, RoundingMode.HALF_UP);
		return new FlightOption(
				id,
				airline,
				number,
				source,
				dest,
				departure,
				arrival,
				durationHours + "h 15m",
				price,
				stops);
	}

	private static BigDecimal bd(int amount) {
		return BigDecimal.valueOf(amount);
	}

	private static BigDecimal classMultiplier(TravelClass travelClass) {
		if (travelClass == null) {
			return BigDecimal.ONE;
		}
		return switch (travelClass) {
			case ECONOMY -> BigDecimal.ONE;
			case PREMIUM_ECONOMY -> new BigDecimal("1.35");
			case BUSINESS -> new BigDecimal("2.10");
		};
	}

	private static String normalize(String city) {
		if (city == null) {
			return "";
		}
		return city.trim().toLowerCase(Locale.ROOT);
	}
}