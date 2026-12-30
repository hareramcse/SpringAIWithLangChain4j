package com.hs.travel_agent.api.dto;

/**
 * Single POST body for {@code /api/travel/{id}/step} — keeps the demo API to three routes.
 */
public record TravelStepRequest(
		String action,
		String flightId,
		String hotelId,
		String roomType,
		String message,
		String reason) {

	public TravelStepAction parsedAction() {
		if (action == null || action.isBlank()) {
			throw new IllegalArgumentException("action is required");
		}
		return TravelStepAction.valueOf(action.trim().toUpperCase());
	}

	public enum TravelStepAction {
		SELECT_FLIGHT,
		HOTEL_SEARCH,
		SKIP_HOTEL,
		SELECT_HOTEL,
		PAY,
		CANCEL
	}
}