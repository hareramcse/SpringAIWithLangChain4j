package com.hs.travel_agent.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.hs.travel_agent.domain.HotelOption;

public final class HotelOptionSupport {

	private static final Pattern STAR_RATING =
			Pattern.compile("(\\d(?:\\.\\d)?)\\s*-?\\s*star", Pattern.CASE_INSENSITIVE);

	private HotelOptionSupport() {
	}

	public static List<HotelOption> normalizeList(Object raw) {
		if (!(raw instanceof List<?> list)) {
			return List.of();
		}
		List<HotelOption> out = new ArrayList<>(list.size());
		int index = 0;
		for (Object item : list) {
			HotelOption option = toHotelOption(item, index++);
			if (option != null) {
				out.add(option);
			}
		}
		return out;
	}

	private static HotelOption toHotelOption(Object item, int index) {
		if (item instanceof HotelOption hotel) {
			return hotel.withResolvedName(fallbackName(hotel, index));
		}
		if (item instanceof Map<?, ?> map) {
			return fromMap(map, index);
		}
		return null;
	}

	@SuppressWarnings("unchecked")
	private static HotelOption fromMap(Map<?, ?> map, int index) {
		String hotelId = stringAt(map, "hotelId", "hotel_id");
		if (hotelId == null) {
			hotelId = "HTL-" + (index + 1);
		}
		String name = stringAt(map, "hotelName", "hotel_name", "title", "name");
		String location = stringAt(map, "location", "content", "description");
		double rating = displayRating(map, name, location);
		String roomType = stringAt(map, "roomType", "room_type");
		if (roomType == null) {
			roomType = "Standard";
		}
		BigDecimal nightly = decimalAt(map, "pricePerNight", "price_per_night");
		if (nightly == null) {
			nightly = BigDecimal.valueOf(3200 + index * 450L);
		}
		int nights = intAt(map, "nights");
		if (nights <= 0) {
			nights = 1;
		}
		BigDecimal total = decimalAt(map, "totalAccommodationCost", "total_accommodation_cost");
		if (total == null) {
			total = nightly.multiply(BigDecimal.valueOf(nights));
		}
		boolean available = boolAt(map, "available", true);
		var option = new HotelOption(
				hotelId,
				name != null ? name : "",
				location != null ? location : "",
				Math.round(rating * 10.0) / 10.0,
				roomType,
				nightly,
				nights,
				total,
				available);
		return option.withResolvedName("Hotel " + (index + 1));
	}

	private static String fallbackName(HotelOption hotel, int index) {
		if (hotel.location() != null && !hotel.location().isBlank()) {
			int dash = hotel.location().indexOf('—');
			if (dash >= 0 && dash + 1 < hotel.location().length()) {
				String part = hotel.location().substring(dash + 1).trim();
				if (part.length() >= 4) {
					return part.length() > 72 ? part.substring(0, 72).trim() + "…" : part;
				}
			}
		}
		return "Hotel " + (index + 1);
	}

	private static double displayRating(Map<?, ?> map, String title, String location) {
		double stored = doubleAt(map, "rating");
		if (stored >= 1.1 && stored <= 5.0) {
			return Math.round(stored * 10.0) / 10.0;
		}
		return parseStarRating(title != null ? title : "", location != null ? location : "");
	}

	/** Parses "4 star" / "5-star" from Tavily snippets; defaults to 4.0. */
	public static double parseStarRating(String title, String snippet) {
		String blob = Stream.of(title, snippet)
				.filter(s -> s != null && !s.isBlank())
				.collect(Collectors.joining(" "));
		if (!blob.isBlank()) {
			Matcher matcher = STAR_RATING.matcher(blob);
			if (matcher.find()) {
				double stars = Double.parseDouble(matcher.group(1));
				return Math.round(Math.min(5.0, Math.max(1.0, stars)) * 10.0) / 10.0;
			}
		}
		return 4.0;
	}

	private static String stringAt(Map<?, ?> map, String... keys) {
		for (String key : keys) {
			Object v = map.get(key);
			if (v == null) {
				continue;
			}
			String s = v.toString().trim();
			if (!s.isBlank() && !"null".equalsIgnoreCase(s)) {
				return s;
			}
		}
		return null;
	}

	private static double doubleAt(Map<?, ?> map, String... keys) {
		for (String key : keys) {
			Object v = map.get(key);
			if (v instanceof Number n) {
				return n.doubleValue();
			}
			if (v != null) {
				try {
					return Double.parseDouble(v.toString());
				} catch (NumberFormatException ignored) {
					// try next key
				}
			}
		}
		return 0;
	}

	private static int intAt(Map<?, ?> map, String key) {
		Object v = map.get(key);
		if (v instanceof Number n) {
			return n.intValue();
		}
		if (v != null) {
			try {
				return Integer.parseInt(v.toString());
			} catch (NumberFormatException ignored) {
				return 0;
			}
		}
		return 0;
	}

	private static BigDecimal decimalAt(Map<?, ?> map, String... keys) {
		for (String key : keys) {
			Object v = map.get(key);
			if (v instanceof BigDecimal bd) {
				return bd;
			}
			if (v instanceof Number n) {
				return BigDecimal.valueOf(n.doubleValue());
			}
			if (v != null) {
				try {
					return new BigDecimal(v.toString());
				} catch (NumberFormatException ignored) {
					// try next key
				}
			}
		}
		return null;
	}

	private static boolean boolAt(Map<?, ?> map, String key, boolean defaultValue) {
		Object v = map.get(key);
		if (v instanceof Boolean b) {
			return b;
		}
		if (v != null) {
			return Boolean.parseBoolean(v.toString().toLowerCase(Locale.ROOT));
		}
		return defaultValue;
	}
}