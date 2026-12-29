package com.hs.travel_agent.api.dto;

import java.util.List;

import com.hs.travel_agent.domain.BookingReferences;
import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.HitlStage;
import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.InvoiceDetails;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.domain.WeatherForecast;
import com.hs.travel_agent.domain.WorkflowStage;
import com.hs.travel_agent.workflow.TravelWorkflowState;

public record TravelWorkflowResponse(
		String workflowId,
		WorkflowStage stage,
		HitlStage pendingHitl,
		String errorMessage,
		TravelRequirements requirements,
		List<FlightOption> flightOptions,
		FlightOption selectedFlight,
		WeatherForecast weather,
		List<HotelOption> hotelOptions,
		HotelOption selectedHotel,
		InvoiceDetails quotation,
		InvoiceDetails finalInvoice,
		BookingReferences bookingReferences,
		String advisorNotes,
		String stepGuidance,
		String stepSummary,
		String flightIndicativeNote,
		Boolean hotelWanted,
		String tripNotes) {

	public static TravelWorkflowResponse from(TravelWorkflowState state) {
		if (state == null) {
			return null;
		}
		var flights = state.flightOptions();
		var hotels = state.hotelOptions();
		String advisor = com.hs.travel_agent.service.TravelAdvisor.summarize(
				state.requirements(),
				state.weather(),
				flights,
				hotels);
		return new TravelWorkflowResponse(
				state.workflowId(),
				state.stage(),
				state.pendingHitl(),
				state.errorMessage(),
				state.requirements(),
				flights,
				state.selectedFlight(),
				state.weather(),
				hotels,
				state.selectedHotel(),
				state.invoice(),
				state.finalInvoice(),
				state.bookingReferences(),
				advisor,
				com.hs.travel_agent.hitl.HitlGuidance.forStage(state.pendingHitl()),
				state.stepSummary(),
				state.flightIndicativeNote(),
				state.hotelWanted(),
				state.tripNotes());
	}
}