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
		return searchFlightOptions(req, workflowId).options();
	}

	public FlightSearchOutcome searchFlightOptions(TravelRequirements req, String workflowId) {
		return tracer.trace("FlightAgent", workflowId, () -> {
			var raw = flights.search(req);
			if (raw.isEmpty()) {
				return FlightSearchOutcome.of(List.of());
			}
			var filtered = OptionFilters.flights(raw, req);
			if (!filtered.isEmpty()) {
				return FlightSearchOutcome.of(filtered);
			}
			var scheduleMatch = OptionFilters.flightsIgnoringBudget(raw, req);
			if (flights.indicativeFaresOnly() && !scheduleMatch.isEmpty() && req.maxBudgetInr() != null) {
				String note = "Found " + raw.size()
						+ " flight schedule(s), but indicative fares exceed your ₹" + req.maxBudgetInr()
						+ " budget. Showing routes that match your other preferences — confirm fare before booking.";
				return new FlightSearchOutcome(scheduleMatch, note);
			}
			if (flights.indicativeFaresOnly() && !scheduleMatch.isEmpty()) {
				return FlightSearchOutcome.of(scheduleMatch);
			}
			throw new IllegalStateException(filterMismatchHint(raw.size(), req));
		});
	}

	private static String filterMismatchHint(int rawCount, TravelRequirements req) {
		var parts = new java.util.ArrayList<String>();
		if (req.maxStops() != null) {
			parts.add(req.maxStops() == 0 ? "non-stop only" : "at most " + req.maxStops() + " stop(s)");
		}
		if (req.maxBudgetInr() != null) {
			parts.add("max budget ₹" + req.maxBudgetInr());
		}
		String constraints = parts.isEmpty() ? "your filters" : String.join(" and ", parts);
		return "Found " + rawCount + " flight schedule(s), but none match " + constraints
				+ ". Try broader preferences (higher budget, allow stops, or a nearer date).";
	}

	public WeatherForecast forecast(TravelRequirements req, String workflowId) {
		return tracer.trace("WeatherAgent", workflowId, () -> weather.forecast(req));
	}

	public List<HotelOption> searchHotels(TravelRequirements req, String workflowId) {
		return tracer.trace("HotelAgent", workflowId, () -> {
			return OptionFilters.hotels(hotels.search(req), req);
		});
	}

	public InvoiceDetails quotation(TravelRequirements req, FlightOption flight, HotelOption hotel, String workflowId) {
		return tracer.trace("InvoiceAgent", workflowId, () -> invoiceCalculator.quotation(req, flight, hotel));
	}

	public InvoiceDetails finalInvoice(InvoiceDetails quotation, String workflowId) {
		return tracer.trace("InvoiceAgent", workflowId, () -> invoiceCalculator.finalInvoice(quotation, "PAID"));
	}
}