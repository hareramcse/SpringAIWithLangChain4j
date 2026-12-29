package com.hs.travel_agent.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.InvoiceDetails;
import com.hs.travel_agent.domain.TravelRequirements;

@Component
public class InvoiceCalculator {

	private static final BigDecimal GST_RATE = new BigDecimal("0.12");
	private static final BigDecimal SERVICE_FEE = new BigDecimal("250.00");

	public InvoiceDetails quotation(TravelRequirements requirements, FlightOption flight, HotelOption hotel) {
		int passengers = requirements != null ? Math.max(1, requirements.passengers()) : 1;
		BigDecimal flightCharges = flight != null ? flight.price() : BigDecimal.ZERO;
		BigDecimal hotelCharges = hotel != null ? hotel.totalAccommodationCost() : BigDecimal.ZERO;
		BigDecimal subtotal = flightCharges.add(hotelCharges);
		BigDecimal taxes = subtotal.multiply(GST_RATE).setScale(2, RoundingMode.HALF_UP);
		BigDecimal total = subtotal.add(taxes).add(SERVICE_FEE).setScale(2, RoundingMode.HALF_UP);
		return new InvoiceDetails(
				passengers,
				flight,
				hotel,
				flightCharges,
				hotelCharges,
				taxes,
				SERVICE_FEE,
				total,
				"PENDING",
				true);
	}

	public InvoiceDetails finalInvoice(InvoiceDetails quotation, String paymentStatus) {
		if (quotation == null) {
			return null;
		}
		return new InvoiceDetails(
				quotation.passengers(),
				quotation.flight(),
				quotation.hotel(),
				quotation.flightCharges(),
				quotation.hotelCharges(),
				quotation.taxes(),
				quotation.additionalCharges(),
				quotation.totalAmount(),
				paymentStatus,
				false);
	}
}