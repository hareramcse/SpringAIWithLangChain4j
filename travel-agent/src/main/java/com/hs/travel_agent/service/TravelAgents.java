package com.hs.travel_agent.service;

import java.util.List;

import org.springframework.stereotype.Component;

import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.InvoiceDetails;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.domain.WeatherForecast;
import com.hs.travel_agent.observability.AgentExecutionTracer;
import com.hs.travel_agent.provider.FlightSearchProvider;
import com.hs.travel_agent.provider.HotelSearchProvider;
import com.hs.travel_agent.provider.WeatherProvider;

@Component
public class TravelAgents {

	private final FlightSearchProvider flights;
	private final WeatherProvider weather;
	private final HotelSearchProvider hotels;
	private final InvoiceCalculator invoiceCalculator;
	private final AgentExecutionTracer tracer;

	public TravelAgents(
			FlightSearchProvider flights,
			WeatherProvider weather,
			HotelSearchProvider hotels,
			InvoiceCalculator invoiceCalculator,
			AgentExecutionTracer tracer) {
		this.flights = flights;
		this.weather = weather;
		this.hotels = hotels;
		this.invoiceCalculator = invoiceCalculator;
		this.tracer = tracer;
	}

	public List<FlightOption> searchFlights(TravelRequirements req, String workflowId) {
		return tracer.trace("FlightAgent", workflowId, () -> {
			List<FlightOption> options = OptionFilters.flights(flights.search(req), req);
			if (options.isEmpty()) {
				throw new IllegalStateException(
						"No flights match your filters — try raising budget or allowing more stops");
			}
			return options;
		});
	}

	public WeatherForecast forecast(TravelRequirements req, String workflowId) {
		return tracer.trace("WeatherAgent", workflowId, () -> weather.forecast(req));
	}

	public List<HotelOption> searchHotels(TravelRequirements req, String workflowId) {
		return tracer.trace("HotelAgent", workflowId, () -> {
			List<HotelOption> options = OptionFilters.hotels(hotels.search(req), req);
			if (options.isEmpty()) {
				throw new IllegalStateException(
						"No hotels match your filters — try lowering minimum rating or raising budget");
			}
			return options;
		});
	}

	public InvoiceDetails quotation(TravelRequirements req, FlightOption flight, HotelOption hotel, String workflowId) {
		return tracer.trace("InvoiceAgent", workflowId, () -> invoiceCalculator.quotation(req, flight, hotel));
	}

	public InvoiceDetails finalInvoice(InvoiceDetails quotation, String workflowId) {
		return tracer.trace("InvoiceAgent", workflowId, () -> invoiceCalculator.finalInvoice(quotation, "PAID"));
	}
}