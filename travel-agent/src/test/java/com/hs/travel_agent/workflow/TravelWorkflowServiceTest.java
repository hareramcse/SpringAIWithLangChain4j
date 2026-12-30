package com.hs.travel_agent.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.hs.travel_agent.api.dto.TravelStartRequest;
import com.hs.travel_agent.api.dto.TravelStepRequest;
import com.hs.travel_agent.api.dto.TravelWorkflowResponse;
import com.hs.travel_agent.domain.HitlStage;
import com.hs.travel_agent.domain.TravelClass;
import com.hs.travel_agent.domain.WorkflowStage;
import com.hs.travel_agent.support.TravelSpringBootTestBase;

class TravelWorkflowServiceTest extends TravelSpringBootTestBase {

	@Autowired
	TravelWorkflowService workflowService;

	@Test
	void endToEndWorkflowWithHitl() {
		TravelWorkflowResponse started = workflowService.start(new TravelStartRequest(
				null,
				"Bengaluru",
				"Delhi",
				java.time.LocalDate.of(2027, 1, 10),
				java.time.LocalDate.of(2027, 1, 15),
				2,
				1,
				TravelClass.ECONOMY,
				null,
				null,
				null));
		assertThat(started.pendingHitl()).isEqualTo(HitlStage.FLIGHT);
		assertThat(started.flightOptions()).isNotEmpty();

		String workflowId = started.workflowId();
		String flightId = started.flightOptions().getFirst().flightId();

		assertThat(step(workflowId, "SELECT_FLIGHT", flightId, null, null).pendingHitl())
				.isEqualTo(HitlStage.HOTEL_REQUIREMENTS);

		TravelWorkflowResponse afterHotelNl = step(
				workflowId, "HOTEL_SEARCH", null, null, "4 star hotel under 20000");
		assertThat(afterHotelNl.pendingHitl()).isEqualTo(HitlStage.HOTEL);
		assertThat(afterHotelNl.hotelOptions()).isNotEmpty();

		var hotel = afterHotelNl.hotelOptions().getFirst();
		assertThat(step(workflowId, "SELECT_HOTEL", null, hotel.hotelId(), null).pendingHitl())
				.isEqualTo(HitlStage.FINAL_BOOKING);

		TravelWorkflowResponse completed = step(workflowId, "PAY", null, null, null);
		assertThat(completed.stage()).isEqualTo(WorkflowStage.COMPLETED);
		assertThat(completed.finalInvoice()).isNotNull();
		assertThat(completed.bookingReferences().flightBooked()).isTrue();
		assertThat(completed.bookingReferences().hotelBooked()).isTrue();
	}

	private TravelWorkflowResponse step(
			String workflowId, String action, String flightId, String hotelId, String message) {
		return workflowService.step(
				workflowId, new TravelStepRequest(action, flightId, hotelId, null, message, null));
	}
}