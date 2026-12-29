package com.hs.travel_agent.workflow;

import java.util.List;
import java.util.Map;

import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

import com.hs.travel_agent.domain.BookingReferences;
import com.hs.travel_agent.service.HotelOptionSupport;
import com.hs.travel_agent.domain.FlightOption;
import com.hs.travel_agent.domain.HitlDecision;
import com.hs.travel_agent.domain.HitlStage;
import com.hs.travel_agent.domain.HotelOption;
import com.hs.travel_agent.domain.InvoiceDetails;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.domain.WeatherForecast;
import com.hs.travel_agent.domain.WorkflowStage;

public class TravelWorkflowState extends AgentState {

	public static final String WORKFLOW_ID = "workflow_id";
	public static final String REQUIREMENTS = "requirements";
	public static final String STAGE = "stage";
	public static final String ERROR_MESSAGE = "error_message";
	public static final String FLIGHT_OPTIONS = "flight_options";
	public static final String SELECTED_FLIGHT = "selected_flight";
	public static final String WEATHER = "weather";
	public static final String HOTEL_OPTIONS = "hotel_options";
	public static final String SELECTED_HOTEL = "selected_hotel";
	public static final String FLIGHT_APPROVAL = "flight_approval";
	public static final String HOTEL_APPROVAL = "hotel_approval";
	public static final String HOTEL_OPT_IN_APPROVAL = "hotel_opt_in_approval";
	public static final String HOTEL_REQUIREMENTS_APPROVAL = "hotel_requirements_approval";
	public static final String HOTEL_WANTED = "hotel_wanted";
	public static final String FINAL_APPROVAL = "final_approval";
	public static final String PENDING_HITL = "pending_hitl";
	public static final String INVOICE = "invoice";
	public static final String FINAL_INVOICE = "final_invoice";
	public static final String BOOKING_REFERENCES = "booking_references";
	public static final String STARTED_AT_MS = "started_at_ms";
	public static final String STEP_SUMMARY = "step_summary";
	public static final String FLIGHT_INDICATIVE_NOTE = "flight_indicative_note";
	public static final String TRIP_NOTES = "trip_notes";

	public static final Map<String, Channel<?>> SCHEMA = Map.ofEntries(
			Map.entry(WORKFLOW_ID, Channels.bare()),
			Map.entry(REQUIREMENTS, Channels.bare()),
			Map.entry(STAGE, Channels.bare()),
			Map.entry(ERROR_MESSAGE, Channels.bare()),
			Map.entry(FLIGHT_OPTIONS, Channels.bare()),
			Map.entry(SELECTED_FLIGHT, Channels.bare()),
			Map.entry(WEATHER, Channels.bare()),
			Map.entry(HOTEL_OPTIONS, Channels.bare()),
			Map.entry(SELECTED_HOTEL, Channels.bare()),
			Map.entry(FLIGHT_APPROVAL, Channels.bare()),
			Map.entry(HOTEL_APPROVAL, Channels.bare()),
			Map.entry(HOTEL_OPT_IN_APPROVAL, Channels.bare()),
			Map.entry(HOTEL_REQUIREMENTS_APPROVAL, Channels.bare()),
			Map.entry(HOTEL_WANTED, Channels.bare()),
			Map.entry(FINAL_APPROVAL, Channels.bare()),
			Map.entry(PENDING_HITL, Channels.bare()),
			Map.entry(INVOICE, Channels.bare()),
			Map.entry(FINAL_INVOICE, Channels.bare()),
			Map.entry(BOOKING_REFERENCES, Channels.bare()),
			Map.entry(STARTED_AT_MS, Channels.bare()),
			Map.entry(STEP_SUMMARY, Channels.bare()),
			Map.entry(FLIGHT_INDICATIVE_NOTE, Channels.bare()),
			Map.entry(TRIP_NOTES, Channels.bare()));

	public TravelWorkflowState(Map<String, Object> initData) {
		super(initData);
	}

	public String workflowId() {
		return value(WORKFLOW_ID).map(Object::toString).orElse("");
	}

	public TravelRequirements requirements() {
		return value(REQUIREMENTS).map(TravelRequirements.class::cast).orElse(null);
	}

	public TravelRequirements requireRequirements() {
		TravelRequirements requirements = requirements();
		if (requirements == null) {
			throw new IllegalStateException("Travel requirements missing from workflow state");
		}
		return requirements;
	}

	public WorkflowStage stage() {
		return value(STAGE)
				.map(v -> v instanceof WorkflowStage ws ? ws : WorkflowStage.valueOf(v.toString()))
				.orElse(WorkflowStage.INITIALIZED);
	}

	public String errorMessage() {
		return value(ERROR_MESSAGE).map(Object::toString).orElse(null);
	}

	@SuppressWarnings("unchecked")
	public List<FlightOption> flightOptions() {
		return value(FLIGHT_OPTIONS).map(v -> (List<FlightOption>) v).orElse(List.of());
	}

	public FlightOption selectedFlight() {
		return value(SELECTED_FLIGHT).map(FlightOption.class::cast).orElse(null);
	}

	public WeatherForecast weather() {
		return value(WEATHER).map(WeatherForecast.class::cast).orElse(null);
	}

	public List<HotelOption> hotelOptions() {
		return HotelOptionSupport.normalizeList(value(HOTEL_OPTIONS).orElse(null));
	}

	public HotelOption selectedHotel() {
		return value(SELECTED_HOTEL)
				.map(v -> v instanceof HotelOption ho ? ho : HotelOptionSupport.normalizeList(List.of(v)).stream()
						.findFirst()
						.orElse(null))
				.orElse(null);
	}

	public HitlDecision flightApproval() {
		return hitlDecision(FLIGHT_APPROVAL);
	}

	public HitlDecision hotelApproval() {
		return hitlDecision(HOTEL_APPROVAL);
	}

	public HitlDecision hotelOptInApproval() {
		return hitlDecision(HOTEL_OPT_IN_APPROVAL);
	}

	public HitlDecision hotelRequirementsApproval() {
		return hitlDecision(HOTEL_REQUIREMENTS_APPROVAL);
	}

	public Boolean hotelWanted() {
		return value(HOTEL_WANTED).map(v -> v instanceof Boolean b ? b : Boolean.parseBoolean(v.toString())).orElse(null);
	}

	public HitlDecision finalApproval() {
		return hitlDecision(FINAL_APPROVAL);
	}

	public HitlStage pendingHitl() {
		return value(PENDING_HITL)
				.map(v -> v instanceof HitlStage hs ? hs : HitlStage.valueOf(v.toString()))
				.orElse(null);
	}

	public InvoiceDetails invoice() {
		return value(INVOICE).map(InvoiceDetails.class::cast).orElse(null);
	}

	public InvoiceDetails finalInvoice() {
		return value(FINAL_INVOICE).map(InvoiceDetails.class::cast).orElse(null);
	}

	public BookingReferences bookingReferences() {
		return value(BOOKING_REFERENCES).map(BookingReferences.class::cast).orElse(null);
	}

	public String stepSummary() {
		return value(STEP_SUMMARY).map(Object::toString).orElse(null);
	}

	public String flightIndicativeNote() {
		return value(FLIGHT_INDICATIVE_NOTE).map(Object::toString).orElse(null);
	}

	public String tripNotes() {
		return value(TRIP_NOTES).map(Object::toString).orElse(null);
	}

	public long startedAtMs() {
		return value(STARTED_AT_MS).map(v -> {
			if (v instanceof Number n) {
				return n.longValue();
			}
			return Long.parseLong(v.toString());
		}).orElse(System.currentTimeMillis());
	}

	private HitlDecision hitlDecision(String key) {
		return value(key)
				.map(v -> v instanceof HitlDecision hd ? hd : HitlDecision.valueOf(v.toString()))
				.orElse(HitlDecision.PENDING);
	}
}