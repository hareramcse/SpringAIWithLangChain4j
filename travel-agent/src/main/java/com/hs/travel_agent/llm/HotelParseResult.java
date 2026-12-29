package com.hs.travel_agent.llm;

public record HotelParseResult(
		Double minHotelRating,
		Integer maxBudgetInr,
		String preferredHotelName,
		String roomTypeHint,
		String intent,
		String summary) {
}