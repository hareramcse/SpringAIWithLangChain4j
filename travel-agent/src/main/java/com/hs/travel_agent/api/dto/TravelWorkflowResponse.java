package com.hs.travel_agent.api.dto;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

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
				advisorNotes(state.requirements(), state.weather(), flights, hotels),
				state.stepSummary(),
				state.flightIndicativeNote(),
				state.hotelWanted(),
				state.tripNotes());
	}

	private static String advisorNotes(
			TravelRequirements req,
			WeatherForecast weather,
			List<FlightOption> flights,
			List<HotelOption> hotels) {
		StringBuilder sb = new StringBuilder();
		if (weather != null && weather.advisory() != null && !weather.advisory().isBlank()) {
			sb.append(weather.advisory()).append(' ');
		}
		if (flights != null && !flights.isEmpty()) {
			FlightOption cheapest = flights.stream().min(Comparator.comparing(FlightOption::price)).orElseThrow();
			sb.append(String.format(Locale.ROOT, "Cheapest: %s (%s). ", cheapest.airlineName(), cheapest.flightId()));
		}
		if (hotels != null && !hotels.isEmpty()) {
			HotelOption topRated = hotels.stream().max(Comparator.comparingDouble(HotelOption::rating)).orElseThrow();
			sb.append(String.format(Locale.ROOT, "Top-rated hotel: %s (%.1f★). ", topRated.hotelName(), topRated.rating()));
		}
		if (req != null && req.maxBudgetInr() != null) {
			sb.append(String.format(Locale.ROOT, "Budget cap: ₹%d per major line item. ", req.maxBudgetInr()));
		}
		return sb.toString().trim();
	}
}