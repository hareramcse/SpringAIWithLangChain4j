package com.hs.travel_agent.provider.tavily;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class TavilyHotelSearchProviderTest {

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	@Test
	void emptyTitleUsesUrlSlug() throws Exception {
		var row = jsonMapper.readTree(
				"""
						{"title":"","url":"https://www.booking.com/hotel/in/leela-palace-new-delhi.html","score":0.5047453,"content":""}
						""");
		var option = TavilyHotelSearchProvider.mapRow(row, "Delhi", 2, 1, 0);
		assertThat(option.hotelName()).isEqualTo("Leela Palace New Delhi");
		assertThat(option.rating()).isEqualTo(4.0);
	}

	@Test
	void parsesStarRatingFromSnippet() throws Exception {
		var row = jsonMapper.readTree(
				"""
						{"title":"","content":"5-star luxury hotel in Connaught Place","score":0.99}
						""");
		var option = TavilyHotelSearchProvider.mapRow(row, "Delhi", 1, 1, 1);
		assertThat(option.hotelName()).isEqualTo("5-star luxury hotel in Connaught Place");
		assertThat(option.rating()).isEqualTo(5.0);
	}

	@Test
	void usesTitleWhenPresent() throws Exception {
		var row = jsonMapper.readTree(
				"""
						{"title":"Taj Mahal Tower, Mumbai","content":"4 star hotel","score":0.12}
						""");
		var option = TavilyHotelSearchProvider.mapRow(row, "Mumbai", 1, 1, 0);
		assertThat(option.hotelName()).isEqualTo("Taj Mahal Tower, Mumbai");
		assertThat(option.rating()).isEqualTo(4.0);
	}
}