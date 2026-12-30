package com.hs.travel_agent.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.InvoiceDetails;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.domain.WeatherForecast;
import com.hs.travel_agent.provider.FlightSearchProvider;
import com.hs.travel_agent.provider.HotelSearchProvider;
import com.hs.travel_agent.provider.WeatherProvider;

@Component
public class TravelAgents {

	private static final Logger log = LoggerFactory.getLogger(TravelAgents.class);

	private final FlightSearchProvider flights;
	private final WeatherProvider weather;
	private final HotelSearchProvider hotels;
	private final InvoiceCalculator invoiceCalculator;

	public TravelAgents(
			FlightSearchProvider flights,
			WeatherProvider weather,
			HotelSearchProvider hotels,
			InvoiceCalculator invoiceCalculator) {
		this.flights = flights;
		this.weather = weather;
		this.hotels = hotels;
		this.invoiceCalculator = invoiceCalculator;
	}

	public FlightSearchOutcome searchFlightOptions(TravelRequirements req, String workflowId) {
		return trace("FlightAgent", workflowId, () -> {
			var raw = flights.search(req);
			if (raw.isEmpty()) {
				return FlightSearchOutcome.of(List.of());
			}
			var filtered = filterFlights(raw, req, true);
			if (!filtered.isEmpty()) {
				return FlightSearchOutcome.of(filtered);
			}
			var scheduleMatch = filterFlights(raw, req, false);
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

	public WeatherForecast forecast(TravelRequirements req, String workflowId) {
		return trace("WeatherAgent", workflowId, () -> weather.forecast(req));
	}

	public List<HotelOption> searchHotels(TravelRequirements req, String workflowId) {
		return trace("HotelAgent", workflowId, () -> filterHotels(hotels.search(req), req));
	}

	public InvoiceDetails quotation(TravelRequirements req, FlightOption flight, HotelOption hotel, String workflowId) {
		return trace("InvoiceAgent", workflowId, () -> invoiceCalculator.quotation(req, flight, hotel));
	}

	public InvoiceDetails finalInvoice(InvoiceDetails quotation, String workflowId) {
		return trace("InvoiceAgent", workflowId, () -> invoiceCalculator.finalInvoice(quotation, "PAID"));
	}

	private static List<FlightOption> filterFlights(List<FlightOption> options, TravelRequirements req, boolean budget) {
		return options.stream()
				.filter(f -> req.maxStops() == null || f.stops() <= req.maxStops())
				.filter(f -> !budget
						|| req.maxBudgetInr() == null
						|| f.price().compareTo(BigDecimal.valueOf(req.maxBudgetInr())) <= 0)
				.sorted(Comparator.comparing(FlightOption::price))
				.toList();
	}

	private static List<HotelOption> filterHotels(List<HotelOption> options, TravelRequirements req) {
		double minRating = req.minHotelRating() != null ? req.minHotelRating() : 0;
		Integer hotelCap = req.hotelMaxBudgetInr();
		return options.stream()
				.filter(h -> h.rating() >= minRating)
				.filter(h -> hotelCap == null
						|| h.totalAccommodationCost().compareTo(BigDecimal.valueOf(hotelCap)) <= 0)
				.sorted(Comparator.comparing(HotelOption::totalAccommodationCost))
				.toList();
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

	private <T> T trace(String agent, String workflowId, java.util.concurrent.Callable<T> work) {
		long start = System.nanoTime();
		try {
			T result = work.call();
			log.info("agent={} workflowId={} durationMs={} error=false", agent, workflowId, elapsedMs(start));
			return result;
		} catch (Exception ex) {
			log.info("agent={} workflowId={} durationMs={} error=true", agent, workflowId, elapsedMs(start));
			if (ex instanceof RuntimeException runtime) {
				throw runtime;
			}
			throw new IllegalStateException(ex);
		}
	}

	private static long elapsedMs(long startNanos) {
		return (System.nanoTime() - startNanos) / 1_000_000;
	}

	public record FlightSearchOutcome(List<FlightOption> options, String indicativePriceNote) {
		public FlightSearchOutcome {
			options = options == null ? List.of() : List.copyOf(options);
		}

		public static FlightSearchOutcome of(List<FlightOption> options) {
			return new FlightSearchOutcome(options, null);
		}
	}
}