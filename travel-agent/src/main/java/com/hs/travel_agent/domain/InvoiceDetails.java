package com.hs.travel_agent.domain;

import java.io.Serializable;
import java.math.BigDecimal;

public record InvoiceDetails(
		int passengers,
		FlightOption flight,
		HotelOption hotel,
		BigDecimal flightCharges,
		BigDecimal hotelCharges,
		BigDecimal taxes,
		BigDecimal additionalCharges,
		BigDecimal totalAmount,
		String paymentStatus,
		boolean quotationOnly) implements Serializable {
}