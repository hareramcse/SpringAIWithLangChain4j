package com.hs.travel_agent.hitl;

import com.hs.travel_agent.domain.HitlStage;

public final class HitlGuidance {

	private HitlGuidance() {
	}

	public static String forStage(HitlStage stage) {
		if (stage == null) {
			return null;
		}
		return switch (stage) {
			case FLIGHT -> "Select a flight from the results, then confirm booking.";
			case HOTEL_OPT_IN -> "Choose whether to add a hotel at your destination.";
			case HOTEL_REQUIREMENTS -> "Describe hotel preferences in natural language, then search.";
			case HOTEL -> "Select a hotel from the results, then confirm booking.";
			case FINAL_BOOKING -> "Review the invoice, then confirm payment or cancel.";
		};
	}
}