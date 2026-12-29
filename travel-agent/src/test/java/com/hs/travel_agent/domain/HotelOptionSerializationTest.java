package com.hs.travel_agent.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.springframework.boot.test.json.JacksonTester;

@JsonTest
class HotelOptionSerializationTest {

	@Autowired
	JacksonTester<HotelOption> json;

	@Test
	void writesCamelCaseHotelName() throws Exception {
		HotelOption hotel = new HotelOption(
				"HTL-abc",
				"The Leela Palace",
				"Delhi",
				4.5,
				"Deluxe",
				new BigDecimal("12000"),
				3,
				new BigDecimal("36000"),
				true);
		assertThat(json.write(hotel)).hasJsonPathStringValue("$.hotelName", "The Leela Palace");
		assertThat(json.write(hotel)).hasJsonPathNumberValue("$.rating", 4.5);
	}
}