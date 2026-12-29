package com.hs.travel_agent.domain;

import java.io.Serializable;
import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;

public record HotelOption(
		@JsonProperty("hotelId") String hotelId,
		@JsonProperty("hotelName") @JsonAlias({ "hotel_name", "name", "title" }) String hotelName,
		@JsonProperty("location") String location,
		@JsonProperty("rating") double rating,
		@JsonProperty("roomType") @JsonAlias("room_type") String roomType,
		@JsonProperty("pricePerNight") @JsonAlias("price_per_night") BigDecimal pricePerNight,
		@JsonProperty("nights") int nights,
		@JsonProperty("totalAccommodationCost") @JsonAlias("total_accommodation_cost") BigDecimal totalAccommodationCost,
		@JsonProperty("available") boolean available) implements Serializable {

	/** Ensures a non-blank display name (e.g. after checkpoint or Tavily rows with only {@code title}). */
	public HotelOption withResolvedName(String fallbackLabel) {
		String resolved = hotelName;
		if (resolved == null || resolved.isBlank()) {
			resolved = fallbackLabel;
		}
		if (resolved == null || resolved.isBlank()) {
			resolved = hotelId != null ? hotelId : "Hotel";
		}
		if (resolved.equals(hotelName)) {
			return this;
		}
		return new HotelOption(
				hotelId,
				resolved,
				location,
				rating,
				roomType,
				pricePerNight,
				nights,
				totalAccommodationCost,
				available);
	}
}