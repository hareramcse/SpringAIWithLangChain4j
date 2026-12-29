package com.hs.travel_agent.api.dto;

/** Natural-language trip search — only field required by the UI. */
public record StartTripRequest(String tripNotes) {
}