package com.hs.travel_agent.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.springframework.boot.test.json.JacksonTester;

import com.hs.travel_agent.api.dto.TravelWorkflowResponse;
import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.WorkflowStage;

@JsonTest
class TravelWorkflowResponseHotelJsonTest {

	@Autowired
	JacksonTester<TravelWorkflowResponse> json;

	@Test
	void hotelOptionsExposeHotelNameInJson() throws Exception {
		var hotel = new HotelOption(
				"HTL-1",
				"Leela Palace New Delhi",
				"Delhi",
				4.5,
				"Deluxe",
				new BigDecimal("12000"),
				2,
				new BigDecimal("24000"),
				true);
		var response = new TravelWorkflowResponse(
				"wf-1",
				WorkflowStage.AWAITING_HOTEL_APPROVAL,
				com.hs.travel_agent.domain.HitlStage.HOTEL,
				null,
				null,
				List.of(),
				null,
				null,
				List.of(hotel),
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null);
		var content = json.write(response);
		assertThat(content).hasJsonPathStringValue("$.hotelOptions[0].hotelName", "Leela Palace New Delhi");
		assertThat(content).hasJsonPathNumberValue("$.hotelOptions[0].rating", 4.5);
	}
}