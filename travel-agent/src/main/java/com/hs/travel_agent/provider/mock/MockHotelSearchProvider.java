package com.hs.travel_agent.provider.mock;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.provider.HotelSearchProvider;

public class MockHotelSearchProvider implements HotelSearchProvider {

	@Override
	public List<HotelOption> search(TravelRequirements requirements) {
		String dest = requirements.destinationCity() != null
				? requirements.destinationCity().trim()
				: "destination";
		int nights = nights(requirements);
		int rooms = Math.max(1, requirements.rooms());

		return List.of(
				hotel("HTL-201", "Grand " + titleCase(dest) + " Plaza", dest + " city center", 4.5, "Deluxe King",
						bd(4500), nights, rooms),
				hotel("HTL-202", "Comfort Inn " + titleCase(dest), dest + " airport road", 4.1, "Standard Twin",
						bd(3200), nights, rooms),
				hotel("HTL-203", "Boutique Stay " + titleCase(dest), dest + " old town", 4.7, "Suite", bd(6800), nights, rooms));
	}

	private static HotelOption hotel(
			String id,
			String name,
			String location,
			double rating,
			String roomType,
			BigDecimal nightly,
			int nights,
			int rooms) {
		BigDecimal total = nightly.multiply(BigDecimal.valueOf(nights)).multiply(BigDecimal.valueOf(rooms))
				.setScale(2, RoundingMode.HALF_UP);
		return new HotelOption(id, name, location, rating, roomType, nightly, nights, total, true);
	}

	private static int nights(TravelRequirements requirements) {
		if (requirements.departureDate() == null || requirements.returnDate() == null) {
			return 1;
		}
		long nights = ChronoUnit.DAYS.between(requirements.departureDate(), requirements.returnDate());
		return (int) Math.max(1, nights);
	}

	private static BigDecimal bd(int amount) {
		return BigDecimal.valueOf(amount);
	}

	private static String titleCase(String value) {
		if (value.isBlank()) {
			return value;
		}
		return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1).toLowerCase(Locale.ROOT);
	}
}