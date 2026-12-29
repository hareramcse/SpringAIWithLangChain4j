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
	void startFromNaturalLanguageOnly() {
		TravelWorkflowResponse started = workflowService.startFromNotes(
				"book a flight for 2 adults from Bangalore to Delhi in business class on 2nd january 2027. "
						+ "flight should be non stop and under 20 thousand");
		assertThat(started.pendingHitl()).isEqualTo(HitlStage.FLIGHT);
		assertThat(started.flightOptions()).isNotEmpty();
		assertThat(started.requirements().sourceCity()).isEqualTo("Bengaluru");
		assertThat(started.requirements().maxStops()).isZero();
	}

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
				null));
		assertThat(started.pendingHitl()).isEqualTo(HitlStage.FLIGHT);
		assertThat(started.flightOptions()).isNotEmpty();
		assertThat(started.weather()).isNotNull();

		String flightId = started.flightOptions().getFirst().flightId();
		String workflowId = started.workflowId();
		TravelWorkflowResponse afterFlight = workflowService.approveFlight(workflowId, flightId);
		assertThat(afterFlight.pendingHitl()).isEqualTo(HitlStage.HOTEL_OPT_IN);

		TravelWorkflowResponse afterOptIn = workflowService.respondHotelOptIn(workflowId, new HotelOptInRequest(true));
		assertThat(afterOptIn.pendingHitl()).isEqualTo(HitlStage.HOTEL_REQUIREMENTS);

		TravelWorkflowResponse afterHotelNl = workflowService.submitHotelRequirements(
				workflowId, new HotelRequirementsRequest("4 star hotel under 20000"));
		assertThat(afterHotelNl.pendingHitl()).isEqualTo(HitlStage.HOTEL);
		assertThat(afterHotelNl.hotelOptions()).isNotEmpty();

		var hotel = afterHotelNl.hotelOptions().getFirst();
		TravelWorkflowResponse afterHotel = workflowService.approveHotel(workflowId, hotel.hotelId(), hotel.roomType());
		assertThat(afterHotel.pendingHitl()).isEqualTo(HitlStage.FINAL_BOOKING);
		assertThat(afterHotel.quotation()).isNotNull();

		TravelWorkflowResponse completed = workflowService.approveBooking(workflowId);
		assertThat(completed.stage()).isEqualTo(WorkflowStage.COMPLETED);
		assertThat(completed.finalInvoice()).isNotNull();
		assertThat(completed.bookingReferences().flightBooked()).isTrue();
		assertThat(completed.bookingReferences().hotelBooked()).isTrue();
	}

	@Test
	void stepBackFromHotelRequirementsAllowsSearchHotelsAgain() throws Exception {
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
				null));
		String workflowId = started.workflowId();
		workflowService.approveFlight(workflowId, started.flightOptions().getFirst().flightId());
		workflowService.respondHotelOptIn(workflowId, new HotelOptInRequest(true));
		assertThat(workflowService.getStatus(workflowId).pendingHitl()).isEqualTo(HitlStage.HOTEL_REQUIREMENTS);

		TravelWorkflowResponse backToOptIn = workflowService.stepBack(workflowId);
		assertThat(backToOptIn.pendingHitl()).isEqualTo(HitlStage.HOTEL_OPT_IN);

		TravelWorkflowResponse requirementsAgain = workflowService.respondHotelOptIn(
				workflowId, new HotelOptInRequest(true));
		assertThat(requirementsAgain.pendingHitl()).isEqualTo(HitlStage.HOTEL_REQUIREMENTS);

		TravelWorkflowResponse afterNl = workflowService.submitHotelRequirements(
				workflowId, new HotelRequirementsRequest("4 star hotel under 20000"));
		assertThat(afterNl.pendingHitl()).isEqualTo(HitlStage.HOTEL);
		assertThat(afterNl.hotelOptions()).isNotEmpty();
	}

	@Test
	void flightOnlySkipsHotelAndInvoiceIsFlightOnly() {
		TravelWorkflowResponse started = workflowService.start(new TravelStartRequest(
				null,
				"Bengaluru",
				"Delhi",
				java.time.LocalDate.of(2027, 1, 2),
				java.time.LocalDate.of(2027, 1, 5),
				2,
				1,
				TravelClass.BUSINESS,
				20_000,
				0));
		String workflowId = started.workflowId();
		workflowService.approveFlight(workflowId, started.flightOptions().getFirst().flightId());
		TravelWorkflowResponse afterSkip = workflowService.respondHotelOptIn(workflowId, new HotelOptInRequest(false));
		assertThat(afterSkip.pendingHitl()).isEqualTo(HitlStage.FINAL_BOOKING);
		assertThat(afterSkip.quotation()).isNotNull();
		assertThat(afterSkip.quotation().hotelCharges()).isEqualByComparingTo(java.math.BigDecimal.ZERO);
		assertThat(afterSkip.hotelWanted()).isFalse();

		TravelWorkflowResponse completed = workflowService.approveBooking(workflowId);
		assertThat(completed.stage()).isEqualTo(WorkflowStage.COMPLETED);
		assertThat(completed.bookingReferences().flightBooked()).isTrue();
		assertThat(completed.bookingReferences().hotelBooked()).isFalse();
	}
}