package com.hs.travel_agent.domain;

public enum HitlStage {
	FLIGHT("flight_approval"),
	HOTEL_OPT_IN("hotel_opt_in_approval"),
	HOTEL_REQUIREMENTS("hotel_requirements_approval"),
	HOTEL("hotel_approval"),
	FINAL_BOOKING("final_approval");

	private final String approvalStateKey;

	HitlStage(String approvalStateKey) {
		this.approvalStateKey = approvalStateKey;
	}

	public String approvalStateKey() {
		return approvalStateKey;
	}
}