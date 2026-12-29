package com.hs.travel_agent.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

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
				"Bengaluru",
				"Delhi",
				java.time.LocalDate.of(2027, 1, 10),
				java.time.LocalDate.of(2027, 1, 15),
				2,
				1,
				TravelClass.ECONOMY,
				null,
				null,
				null,
				null));
		assertThat(started.pendingHitl()).isEqualTo(HitlStage.FLIGHT);
		assertThat(started.flightOptions()).isNotEmpty();
		assertThat(started.weather()).isNotNull();

		String flightId = started.flightOptions().getFirst().flightId();
		String workflowId = started.workflowId();
		TravelWorkflowResponse afterFlight = workflowService.approveFlight(workflowId, flightId);
		assertThat(afterFlight.pendingHitl()).isEqualTo(HitlStage.HOTEL);
		assertThat(afterFlight.hotelOptions()).isNotEmpty();

		var hotel = afterFlight.hotelOptions().getFirst();
		TravelWorkflowResponse afterHotel = workflowService.approveHotel(workflowId, hotel.hotelId(), hotel.roomType());
		assertThat(afterHotel.pendingHitl()).isEqualTo(HitlStage.FINAL_BOOKING);
		assertThat(afterHotel.quotation()).isNotNull();

		TravelWorkflowResponse completed = workflowService.approveBooking(workflowId);
		assertThat(completed.stage()).isEqualTo(WorkflowStage.COMPLETED);
		assertThat(completed.finalInvoice()).isNotNull();
		assertThat(completed.bookingReferences().flightBooked()).isTrue();
		assertThat(completed.bookingReferences().hotelBooked()).isTrue();
	}
}