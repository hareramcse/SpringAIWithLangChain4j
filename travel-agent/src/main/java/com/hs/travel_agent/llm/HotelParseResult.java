package com.hs.travel_agent.llm;

/** Hotel preferences extracted from natural language (hotel step only). */
public record HotelParseResult(Double minHotelRating, Integer maxBudgetInr, String summary) {
}