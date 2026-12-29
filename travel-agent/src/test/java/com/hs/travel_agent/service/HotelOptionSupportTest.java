package com.hs.travel_agent.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class HotelOptionSupportTest {

	@Test
	void mapsTavilyRowShapeToHotelName() {
		var raw = List.of(Map.of(
				"title", "The Oberoi New Delhi",
				"content", "5-star hotel in central Delhi",
				"score", 0.88,
				"url", "https://example.com/hotel/oberoi"));
		var hotels = HotelOptionSupport.normalizeList(raw);
		assertThat(hotels).hasSize(1);
		assertThat(hotels.getFirst().hotelName()).isEqualTo("The Oberoi New Delhi");
		assertThat(hotels.getFirst().rating()).isGreaterThan(1.0);
	}

	@Test
	void fillsBlankHotelNameFromLocation() {
		var option = new com.hs.travel_agent.domain.HotelOption(
				"HTL-1",
				"",
				"Delhi — Near Connaught Place",
				4.0,
				"Standard",
				java.math.BigDecimal.TEN,
				1,
				java.math.BigDecimal.TEN,
				true);
		var hotels = HotelOptionSupport.normalizeList(List.of(option));
		assertThat(hotels.getFirst().hotelName()).contains("Connaught");
	}
}