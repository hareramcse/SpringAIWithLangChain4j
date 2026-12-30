package com.hs.travel_agent.workflow;

import static org.bsc.langgraph4j.GraphDefinition.END;
import static org.bsc.langgraph4j.GraphDefinition.START;
import static org.bsc.langgraph4j.action.AsyncEdgeAction.edge_async;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.springframework.stereotype.Component;

import com.hs.travel_agent.domain.BookingReferences;
import com.hs.travel_agent.domain.HitlDecision;
import com.hs.travel_agent.domain.HitlStage;
import com.hs.travel_agent.domain.WorkflowStage;
import com.hs.travel_agent.provider.TravelBookingProvider;
import com.hs.travel_agent.service.TravelAgents;

/**
 * Builds the LangGraph4j workflow once and reuses the compiled graph.
 * <p>
 * Happy path: collect requirements → parallel flight+weather search → flight HITL →
 * hotel opt-in → (optional) hotel NL + search + HITL → invoice quote → final HITL →
 * mock booking + invoice PDF metadata → completed.
 * <p>
 * Nodes named {@code *Approval}, {@code hotelOptIn}, and {@code hotelRequirements} are
 * {@link CompileConfig#interruptBefore} breakpoints: the API resumes the graph after the user acts.
 */
@Component
public class TravelWorkflowGraphFactory {

	public static final String NODE_COLLECT = "collectTravelRequirements";
	public static final String NODE_PARALLEL_SEARCH = "parallelFlightWeather";
	public static final String NODE_FLIGHT_APPROVAL = "flightApproval";
	public static final String NODE_HOTEL_OPT_IN = "hotelOptIn";
	public static final String NODE_HOTEL_REQUIREMENTS = "hotelRequirements";
	public static final String NODE_HOTEL_AGENT = "hotelAgent";
	public static final String NODE_HOTEL_APPROVAL = "hotelApproval";
	public static final String NODE_INVOICE_AGENT = "invoiceAgent";
	public static final String NODE_FINAL_APPROVAL = "finalBookingApproval";
	public static final String NODE_BOOKING = "bookingExecution";
	public static final String NODE_INVOICE_GEN = "invoiceGeneration";
	public static final String NODE_COMPLETED = "workflowCompleted";

	private final TravelAgents agents;
	private final TravelBookingProvider bookingProvider;
	private final BaseCheckpointSaver checkpointSaver;

	private volatile CompiledGraph<TravelWorkflowState> compiledGraph;

	public TravelWorkflowGraphFactory(
			TravelAgents agents,
			TravelBookingProvider bookingProvider,
			BaseCheckpointSaver checkpointSaver) {
		this.agents = agents;
		this.bookingProvider = bookingProvider;
		this.checkpointSaver = checkpointSaver;
	}

	public CompiledGraph<TravelWorkflowState> compiledGraph() throws GraphStateException {
		CompiledGraph<TravelWorkflowState> graph = compiledGraph;
		if (graph == null) {
			synchronized (this) {
				graph = compiledGraph;
				if (graph == null) {
					var compile = CompileConfig.builder()
							.checkpointSaver(checkpointSaver)
							.releaseThread(false)
							.interruptBefore(
									NODE_FLIGHT_APPROVAL,
									NODE_HOTEL_OPT_IN,
									NODE_HOTEL_REQUIREMENTS,
									NODE_HOTEL_APPROVAL,
									NODE_FINAL_APPROVAL)
							.build();
					compiledGraph = graph = buildGraph().compile(compile);
				}
			}
		}
		return graph;
	}

	private StateGraph<TravelWorkflowState> buildGraph() throws GraphStateException {
		return new StateGraph<>(TravelWorkflowState.SCHEMA, TravelWorkflowState::new)
				.addNode(NODE_COLLECT, node_async(this::collectTravelRequirements))
				.addNode(NODE_PARALLEL_SEARCH, node_async(this::parallelFlightWeather))
				.addNode(NODE_FLIGHT_APPROVAL, node_async(this::flightApproval))
				.addNode(NODE_HOTEL_OPT_IN, node_async(this::hotelOptIn))
				.addNode(NODE_HOTEL_REQUIREMENTS, node_async(this::hotelRequirements))
				.addNode(NODE_HOTEL_AGENT, node_async(this::hotelAgent))
				.addNode(NODE_HOTEL_APPROVAL, node_async(this::hotelApproval))
				.addNode(NODE_INVOICE_AGENT, node_async(this::invoiceAgent))
				.addNode(NODE_FINAL_APPROVAL, node_async(this::finalBookingApproval))
				.addNode(NODE_BOOKING, node_async(this::bookingExecution))
				.addNode(NODE_INVOICE_GEN, node_async(this::invoiceGeneration))
				.addNode(NODE_COMPLETED, node_async(s -> empty()))
				.addEdge(START, NODE_COLLECT)
				.addEdge(NODE_COLLECT, NODE_PARALLEL_SEARCH)
				.addEdge(NODE_PARALLEL_SEARCH, NODE_FLIGHT_APPROVAL)
				.addConditionalEdges(NODE_FLIGHT_APPROVAL, edge_async(s -> routeHitl(
						s.flightApproval(), s.stage(), "hotel_opt_in", "rescan")),
						Map.of(
								"hotel_opt_in", NODE_HOTEL_OPT_IN,
								"rescan", NODE_PARALLEL_SEARCH,
								"failed", NODE_COMPLETED,
								"cancelled", NODE_COMPLETED))
				.addConditionalEdges(NODE_HOTEL_OPT_IN, edge_async(this::routeAfterHotelOptIn),
						Map.of(
								"skip_hotel", NODE_INVOICE_AGENT,
								"collect_requirements", NODE_HOTEL_REQUIREMENTS,
								"failed", NODE_COMPLETED))
				.addConditionalEdges(NODE_HOTEL_REQUIREMENTS, edge_async(this::routeAfterHotelRequirements),
						Map.of(
								"search_hotels", NODE_HOTEL_AGENT,
								"failed", NODE_COMPLETED))
				.addEdge(NODE_HOTEL_AGENT, NODE_HOTEL_APPROVAL)
				.addConditionalEdges(NODE_HOTEL_APPROVAL, edge_async(s -> routeHitl(
						s.hotelApproval(), s.stage(), "invoice", "rescan_hotel")),
						Map.of(
								"invoice", NODE_INVOICE_AGENT,
								"rescan_hotel", NODE_HOTEL_AGENT,
								"failed", NODE_COMPLETED,
								"cancelled", NODE_COMPLETED))
				.addEdge(NODE_INVOICE_AGENT, NODE_FINAL_APPROVAL)
				.addConditionalEdges(NODE_FINAL_APPROVAL, edge_async(s -> routeHitl(
						s.finalApproval(), s.stage(), "book", "cancelled")),
						Map.of("book", NODE_BOOKING, "cancelled", NODE_COMPLETED, "failed", NODE_COMPLETED))
				.addConditionalEdges(NODE_BOOKING, edge_async(this::routeAfterBooking),
						Map.of("invoice", NODE_INVOICE_GEN, "failed", NODE_COMPLETED))
				.addEdge(NODE_INVOICE_GEN, NODE_COMPLETED)
				.addEdge(NODE_COMPLETED, END);
	}

	private Map<String, Object> collectTravelRequirements(TravelWorkflowState state) {
		return state.requirements() == null
				? failed("Travel requirements are missing")
				: stage(WorkflowStage.SEARCHING);
	}

	private Map<String, Object> parallelFlightWeather(TravelWorkflowState state) {
		var req = state.requireRequirements();
		String id = state.workflowId();
		try {
			var flights = CompletableFuture.supplyAsync(() -> agents.searchFlightOptions(req, id));
			var weather = CompletableFuture.supplyAsync(() -> agents.forecast(req, id));
			CompletableFuture.allOf(flights, weather).join();
			var flightOutcome = flights.join();
			var m = awaitingHitl(
					WorkflowStage.AWAITING_FLIGHT_APPROVAL, HitlStage.FLIGHT, HitlDecision.PENDING);
			m.put(TravelWorkflowState.FLIGHT_OPTIONS, flightOutcome.options());
			m.put(TravelWorkflowState.WEATHER, weather.join());
			m.put(TravelWorkflowState.ERROR_MESSAGE, null);
			if (flightOutcome.indicativePriceNote() != null) {
				m.put(TravelWorkflowState.FLIGHT_INDICATIVE_NOTE, flightOutcome.indicativePriceNote());
			}
			return m;
		} catch (Exception ex) {
			return failed(ex.getMessage());
		}
	}

	private Map<String, Object> flightApproval(TravelWorkflowState state) {
		return switch (state.flightApproval()) {
			case APPROVED -> state.selectedFlight() != null
					? afterFlightApproved()
					: failed("Flight approved but none selected");
			case REJECTED -> {
				var m = patch();
				m.put(TravelWorkflowState.SELECTED_FLIGHT, null);
				m.put(TravelWorkflowState.FLIGHT_APPROVAL, HitlDecision.PENDING);
				m.put(TravelWorkflowState.STAGE, WorkflowStage.SEARCHING);
				yield m;
			}
			case PENDING -> empty();
		};
	}

	private static Map<String, Object> afterFlightApproved() {
		var m = patch();
		m.put(TravelWorkflowState.STAGE, WorkflowStage.AWAITING_HOTEL_OPT_IN);
		m.put(TravelWorkflowState.PENDING_HITL, HitlStage.HOTEL_OPT_IN);
		m.put(TravelWorkflowState.HOTEL_OPT_IN_APPROVAL, HitlDecision.PENDING);
		m.put(TravelWorkflowState.STEP_SUMMARY, null);
		m.put(TravelWorkflowState.FLIGHT_INDICATIVE_NOTE, null);
		return m;
	}

	private Map<String, Object> hotelOptIn(TravelWorkflowState state) {
		return switch (state.hotelOptInApproval()) {
			case PENDING -> awaitingHitl(
					WorkflowStage.AWAITING_HOTEL_OPT_IN, HitlStage.HOTEL_OPT_IN, null);
			case APPROVED -> Boolean.FALSE.equals(state.hotelWanted())
					? skipHotelToInvoice()
					: awaitingHitl(
							WorkflowStage.AWAITING_HOTEL_REQUIREMENTS,
							HitlStage.HOTEL_REQUIREMENTS,
							HitlDecision.PENDING);
			case REJECTED -> failed("Hotel step cancelled");
		};
	}

	private static Map<String, Object> skipHotelToInvoice() {
		var m = patch();
		m.put(TravelWorkflowState.HOTEL_WANTED, false);
		m.put(TravelWorkflowState.SELECTED_HOTEL, null);
		m.put(TravelWorkflowState.HOTEL_APPROVAL, HitlDecision.APPROVED);
		m.put(TravelWorkflowState.PENDING_HITL, null);
		m.put(TravelWorkflowState.STAGE, WorkflowStage.QUOTATION_READY);
		return m;
	}

	private String routeAfterHotelOptIn(TravelWorkflowState state) {
		if (state.stage() == WorkflowStage.FAILED) {
			return "failed";
		}
		if (state.hotelOptInApproval() == HitlDecision.APPROVED) {
			return Boolean.FALSE.equals(state.hotelWanted()) ? "skip_hotel" : "collect_requirements";
		}
		return "failed";
	}

	private Map<String, Object> hotelRequirements(TravelWorkflowState state) {
		return switch (state.hotelRequirementsApproval()) {
			case PENDING -> awaitingHitl(
					WorkflowStage.AWAITING_HOTEL_REQUIREMENTS, HitlStage.HOTEL_REQUIREMENTS, null);
			case APPROVED -> {
				var m = patch();
				m.put(TravelWorkflowState.HOTEL_WANTED, true);
				m.put(TravelWorkflowState.PENDING_HITL, null);
				m.put(TravelWorkflowState.STAGE, WorkflowStage.HOTEL_SEARCH);
				yield m;
			}
			case REJECTED -> failed("Hotel requirements step cancelled");
		};
	}

	private String routeAfterHotelRequirements(TravelWorkflowState state) {
		if (state.stage() == WorkflowStage.FAILED) {
			return "failed";
		}
		return state.hotelRequirementsApproval() == HitlDecision.APPROVED ? "search_hotels" : "failed";
	}

	private Map<String, Object> hotelAgent(TravelWorkflowState state) {
		try {
			var m = awaitingHitl(
					WorkflowStage.AWAITING_HOTEL_APPROVAL, HitlStage.HOTEL, HitlDecision.PENDING);
			m.put(TravelWorkflowState.HOTEL_OPTIONS, agents.searchHotels(state.requireRequirements(), state.workflowId()));
			return m;
		} catch (Exception ex) {
			return failed(ex.getMessage());
		}
	}

	private Map<String, Object> hotelApproval(TravelWorkflowState state) {
		return hitlDecision(
				state.hotelApproval(),
				state.selectedHotel() != null,
				"Hotel approved but none selected",
				WorkflowStage.QUOTATION_READY,
				WorkflowStage.HOTEL_SEARCH,
				TravelWorkflowState.SELECTED_HOTEL,
				TravelWorkflowState.HOTEL_APPROVAL);
	}

	private Map<String, Object> invoiceAgent(TravelWorkflowState state) {
		try {
			var m = awaitingHitl(
					WorkflowStage.AWAITING_FINAL_BOOKING_APPROVAL, HitlStage.FINAL_BOOKING, HitlDecision.PENDING);
			m.put(TravelWorkflowState.INVOICE, agents.quotation(
					state.requireRequirements(), state.selectedFlight(), state.selectedHotel(), state.workflowId()));
			return m;
		} catch (Exception ex) {
			return failed(ex.getMessage());
		}
	}

	private Map<String, Object> finalBookingApproval(TravelWorkflowState state) {
		return switch (state.finalApproval()) {
			case APPROVED -> afterHitlApproved(WorkflowStage.BOOKING);
			case REJECTED -> {
				var m = patch();
				m.put(TravelWorkflowState.STAGE, WorkflowStage.CANCELLED);
				m.put(TravelWorkflowState.PENDING_HITL, null);
				yield m;
			}
			case PENDING -> empty();
		};
	}

	private Map<String, Object> bookingExecution(TravelWorkflowState state) {
		int passengers = state.requireRequirements().passengers();
		boolean flightOk = false;
		boolean hotelOk = false;
		String flightRef = null;
		String hotelRef = null;
		String error = null;
		try {
			flightRef = bookingProvider.bookFlight(state.selectedFlight(), passengers);
			flightOk = true;
		} catch (Exception ex) {
			error = "Flight booking failed: " + ex.getMessage();
		}
		boolean skipHotel = Boolean.FALSE.equals(state.hotelWanted()) || state.selectedHotel() == null;
		if (skipHotel) {
			hotelOk = false;
			hotelRef = null;
		} else {
			try {
				hotelRef = bookingProvider.bookHotel(state.selectedHotel(), passengers);
				hotelOk = true;
			} catch (Exception ex) {
				error = (error == null ? "" : error + "; ") + "Hotel booking failed: " + ex.getMessage();
			}
		}
		if (!flightOk) {
			return failed(error != null ? error : "Booking failed");
		}
		var m = patch();
		m.put(TravelWorkflowState.BOOKING_REFERENCES, new BookingReferences(flightRef, hotelRef, flightOk, hotelOk));
		if (!skipHotel && !hotelOk) {
			m.put(TravelWorkflowState.ERROR_MESSAGE, error);
			m.put(TravelWorkflowState.STAGE, WorkflowStage.FAILED);
		}
		return m;
	}

	private String routeAfterBooking(TravelWorkflowState state) {
		if (state.stage() == WorkflowStage.FAILED) {
			return "failed";
		}
		var refs = state.bookingReferences();
		return refs != null && refs.flightBooked() ? "invoice" : "failed";
	}

	private Map<String, Object> invoiceGeneration(TravelWorkflowState state) {
		if (state.invoice() == null) {
			return failed("Quotation missing for final invoice");
		}
		var m = afterHitlApproved(WorkflowStage.COMPLETED);
		m.put(TravelWorkflowState.FINAL_INVOICE, agents.finalInvoice(state.invoice(), state.workflowId()));
		return m;
	}

	/** Small state-map helpers used by graph nodes (kept here so the graph is one place to read). */
	private static Map<String, Object> empty() {
		return Map.of();
	}

	private static HashMap<String, Object> patch() {
		return new HashMap<>();
	}

	private static Map<String, Object> stage(WorkflowStage stage) {
		return Map.of(TravelWorkflowState.STAGE, stage);
	}

	private static Map<String, Object> failed(String message) {
		var m = patch();
		m.put(TravelWorkflowState.STAGE, WorkflowStage.FAILED);
		m.put(TravelWorkflowState.ERROR_MESSAGE, message);
		m.put(TravelWorkflowState.PENDING_HITL, null);
		return m;
	}

	private static Map<String, Object> awaitingHitl(
			WorkflowStage stage, HitlStage hitl, HitlDecision approvalReset) {
		var m = patch();
		m.put(TravelWorkflowState.STAGE, stage);
		m.put(TravelWorkflowState.PENDING_HITL, hitl);
		if (approvalReset != null) {
			m.put(hitl.approvalStateKey(), approvalReset);
		}
		return m;
	}

	private static Map<String, Object> afterHitlApproved(WorkflowStage stage) {
		var m = patch();
		m.put(TravelWorkflowState.STAGE, stage);
		m.put(TravelWorkflowState.PENDING_HITL, null);
		return m;
	}

	private static Map<String, Object> hitlDecision(
			HitlDecision decision,
			boolean selectionPresent,
			String missingSelectionMessage,
			WorkflowStage approvedStage,
			WorkflowStage rejectedStage,
			String selectedStateKey,
			String approvalStateKey) {
		return switch (decision) {
			case APPROVED -> selectionPresent
					? afterHitlApproved(approvedStage)
					: failed(missingSelectionMessage);
			case REJECTED -> {
				var m = patch();
				m.put(selectedStateKey, null);
				m.put(approvalStateKey, HitlDecision.PENDING);
				m.put(TravelWorkflowState.STAGE, rejectedStage);
				yield m;
			}
			case PENDING -> empty();
		};
	}

	private static String routeHitl(
			HitlDecision decision, WorkflowStage stage, String onApprove, String onReject) {
		if (stage == WorkflowStage.FAILED) {
			return "failed";
		}
		if (stage == WorkflowStage.CANCELLED) {
			return "cancelled";
		}
		return switch (decision) {
			case APPROVED -> onApprove;
			case REJECTED -> onReject;
			case PENDING -> "failed";
		};
	}
}