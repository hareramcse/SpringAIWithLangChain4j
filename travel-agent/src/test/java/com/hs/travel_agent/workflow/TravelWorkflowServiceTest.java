package com.hs.travel_agent.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.hs.travel_agent.api.dto.HotelOptInRequest;
import com.hs.travel_agent.api.dto.HotelRequirementsRequest;
import com.hs.travel_agent.api.dto.TravelStartRequest;
import com.hs.travel_agent.api.dto.TravelWorkflowResponse;
import com.hs.travel_agent.domain.HitlStage;
import com.hs.travel_agent.domain.TravelClass;
import com.hs.travel_agent.domain.WorkflowStage;

@SpringBootTest
@ActiveProfiles("test")
class TravelWorkflowServiceTest {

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
		assertThat(workflowService.approveFlight(workflowId, flightId).pendingHitl()).isEqualTo(HitlStage.HOTEL_OPT_IN);
		assertThat(workflowService.respondHotelOptIn(workflowId, new HotelOptInRequest(true)).pendingHitl())
				.isEqualTo(HitlStage.HOTEL_REQUIREMENTS);

		TravelWorkflowResponse afterHotelNl = workflowService.submitHotelRequirements(
				workflowId, new HotelRequirementsRequest("4 star hotel under 20000"));
		assertThat(afterHotelNl.pendingHitl()).isEqualTo(HitlStage.HOTEL);
		assertThat(afterHotelNl.hotelOptions()).isNotEmpty();

		var hotel = afterHotelNl.hotelOptions().getFirst();
		assertThat(workflowService.approveHotel(workflowId, hotel.hotelId(), hotel.roomType()).pendingHitl())
				.isEqualTo(HitlStage.FINAL_BOOKING);

		TravelWorkflowResponse completed = workflowService.approveBooking(workflowId);
		assertThat(completed.stage()).isEqualTo(WorkflowStage.COMPLETED);
		assertThat(completed.finalInvoice()).isNotNull();
		assertThat(completed.bookingReferences().flightBooked()).isTrue();
		assertThat(completed.bookingReferences().hotelBooked()).isTrue();
	}
}