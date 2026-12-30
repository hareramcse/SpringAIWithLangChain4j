package com.hs.travel_agent.workflow;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.GraphResult;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.state.StateSnapshot;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.hs.travel_agent.api.dto.HotelOptInRequest;
import com.hs.travel_agent.api.dto.HotelRequirementsRequest;
import com.hs.travel_agent.api.dto.TravelStartRequest;
import com.hs.travel_agent.api.dto.TravelWorkflowResponse;
import com.hs.travel_agent.api.dto.WorkflowListItem;
import com.hs.travel_agent.domain.HitlDecision;
import com.hs.travel_agent.domain.HitlStage;
import com.hs.travel_agent.domain.TravelCatalog;
import com.hs.travel_agent.domain.TravelClass;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.hitl.TravelHitlStore;
import com.hs.travel_agent.llm.HotelParseResult;
import com.hs.travel_agent.llm.NaturalLanguageTravelParser;
import com.hs.travel_agent.llm.TripParseResult;

@Service
public class TravelWorkflowService {

	private final TravelWorkflowGraphFactory graphFactory;
	private final TravelHitlStore hitlStore;
	private final NaturalLanguageTravelParser nlParser;

	public TravelWorkflowService(
			TravelWorkflowGraphFactory graphFactory,
			TravelHitlStore hitlStore,
			NaturalLanguageTravelParser nlParser) {
		this.graphFactory = graphFactory;
		this.hitlStore = hitlStore;
		this.nlParser = nlParser;
	}

	public TripParseResult parseTripDescription(String naturalLanguage) {
		return nlParser.parseTrip(naturalLanguage, LocalDate.now());
	}

	public TravelWorkflowResponse startFromNotes(String tripNotes) {
		if (!StringUtils.hasText(tripNotes)) {
			throw new IllegalArgumentException("Describe your trip in the text box");
		}
		TripParseResult parsed = nlParser.parseTrip(tripNotes.trim(), LocalDate.now());
		if (parsed == null) {
			throw new IllegalArgumentException("Could not understand that trip description — include from/to cities and dates");
		}
		return start(nlParser.toStartRequest(parsed, tripNotes.trim()));
	}

	public TravelWorkflowResponse researchFromNotes(String workflowId, String tripNotes) {
		requirePending(workflowId, HitlStage.FLIGHT);
		if (!StringUtils.hasText(tripNotes)) {
			throw new IllegalArgumentException("Describe your trip in the text box");
		}
		TripParseResult parsed = nlParser.parseTrip(tripNotes.trim(), LocalDate.now());
		if (parsed == null) {
			throw new IllegalArgumentException("Could not understand that trip description — include from/to cities and dates");
		}
		var updates = new HashMap<String, Object>();
		updates.put(TravelWorkflowState.REQUIREMENTS, toRequirements(nlParser.toStartRequest(parsed, tripNotes.trim())));
		updates.put(TravelWorkflowState.TRIP_NOTES, tripNotes.trim());
		resetDownstreamAfterFlightEdit(updates);
		updates.put(TravelWorkflowState.STAGE, com.hs.travel_agent.domain.WorkflowStage.SEARCHING);
		updates.put(TravelWorkflowState.PENDING_HITL, null);
		patchCheckpoint(workflowId, updates, TravelWorkflowGraphFactory.NODE_PARALLEL_SEARCH);
		return run(GraphInput.resume(Map.of()), workflowId);
	}

	public TravelWorkflowResponse start(TravelStartRequest request) {
		String workflowId = UUID.randomUUID().toString();
		var init = new HashMap<String, Object>();
		init.put(TravelWorkflowState.WORKFLOW_ID, workflowId);
		init.put(TravelWorkflowState.REQUIREMENTS, toRequirements(request));
		if (StringUtils.hasText(request.tripNotes())) {
			init.put(TravelWorkflowState.TRIP_NOTES, request.tripNotes().trim());
		}
		init.put(TravelWorkflowState.FLIGHT_APPROVAL, HitlDecision.PENDING);
		init.put(TravelWorkflowState.HOTEL_APPROVAL, HitlDecision.PENDING);
		init.put(TravelWorkflowState.HOTEL_OPT_IN_APPROVAL, HitlDecision.PENDING);
		init.put(TravelWorkflowState.HOTEL_REQUIREMENTS_APPROVAL, HitlDecision.PENDING);
		init.put(TravelWorkflowState.FINAL_APPROVAL, HitlDecision.PENDING);
		init.put(TravelWorkflowState.STARTED_AT_MS, System.currentTimeMillis());
		return run(GraphInput.args(init), workflowId);
	}

	public TravelWorkflowResponse getStatus(String workflowId) {
		return TravelWorkflowResponse.from(requireState(workflowId));
	}

	public TravelWorkflowResponse approveFlight(String workflowId, String flightId) {
		requirePending(workflowId, HitlStage.FLIGHT);
		var state = requireState(workflowId);
		var selected = state.flightOptions().stream()
				.filter(f -> f.flightId().equals(flightId))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Unknown flight id: " + flightId));
		hitlStore.markDecided(workflowId, true);
		return resume(workflowId, Map.of(
				TravelWorkflowState.SELECTED_FLIGHT, selected,
				TravelWorkflowState.FLIGHT_APPROVAL, HitlDecision.APPROVED));
	}

	public TravelWorkflowResponse respondHotelOptIn(String workflowId, HotelOptInRequest request) {
		requirePending(workflowId, HitlStage.HOTEL_OPT_IN);
		boolean want = request != null && request.wantHotel();
		var state = requireState(workflowId);
		if (!want) {
			hitlStore.markDecided(workflowId, true);
			return resume(workflowId, Map.of(
					TravelWorkflowState.HOTEL_WANTED, false,
					TravelWorkflowState.HOTEL_OPT_IN_APPROVAL, HitlDecision.APPROVED));
		}
		if (state.hotelOptInApproval() == HitlDecision.APPROVED) {
			var updates = new HashMap<String, Object>();
			updates.put(TravelWorkflowState.HOTEL_WANTED, true);
			updates.put(TravelWorkflowState.PENDING_HITL, HitlStage.HOTEL_REQUIREMENTS);
			updates.put(TravelWorkflowState.STAGE, com.hs.travel_agent.domain.WorkflowStage.AWAITING_HOTEL_REQUIREMENTS);
			updates.put(TravelWorkflowState.HOTEL_REQUIREMENTS_APPROVAL, HitlDecision.PENDING);
			updates.put(TravelWorkflowState.STEP_SUMMARY, null);
			return patchCheckpointAndReturn(workflowId, updates, TravelWorkflowGraphFactory.NODE_HOTEL_REQUIREMENTS);
		}
		hitlStore.markDecided(workflowId, true);
		return resume(workflowId, Map.of(
				TravelWorkflowState.HOTEL_WANTED, true,
				TravelWorkflowState.HOTEL_OPT_IN_APPROVAL, HitlDecision.APPROVED));
	}

	public TravelWorkflowResponse submitHotelRequirements(String workflowId, HotelRequirementsRequest request) {
		requirePending(workflowId, HitlStage.HOTEL_REQUIREMENTS);
		String message = request != null ? request.message() : null;
		if (!StringUtils.hasText(message)) {
			throw new IllegalArgumentException("Describe your hotel preferences in natural language");
		}
		var state = requireState(workflowId);
		HotelParseResult parsed = nlParser.parseHotelRequirements(message, state.requireRequirements());
		TravelRequirements merged = nlParser.mergeHotelPreferences(state.requireRequirements(), parsed);
		hitlStore.markDecided(workflowId, true);
		var updates = new HashMap<String, Object>();
		updates.put(TravelWorkflowState.REQUIREMENTS, merged);
		updates.put(TravelWorkflowState.HOTEL_REQUIREMENTS_APPROVAL, HitlDecision.APPROVED);
		if (parsed != null && parsed.summary() != null) {
			updates.put(TravelWorkflowState.STEP_SUMMARY, parsed.summary());
		}
		patchCheckpoint(workflowId, updates, TravelWorkflowGraphFactory.NODE_HOTEL_REQUIREMENTS);
		return run(GraphInput.resume(Map.of()), workflowId);
	}

	public TravelWorkflowResponse approveHotel(String workflowId, String hotelId, String roomType) {
		requirePending(workflowId, HitlStage.HOTEL);
		var state = requireState(workflowId);
		var selected = state.hotelOptions().stream()
				.filter(h -> h.hotelId().equals(hotelId))
				.filter(h -> !StringUtils.hasText(roomType) || h.roomType().equalsIgnoreCase(roomType))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Unknown hotel selection"));
		hitlStore.markDecided(workflowId, true);
		return resume(workflowId, Map.of(
				TravelWorkflowState.SELECTED_HOTEL, selected,
				TravelWorkflowState.HOTEL_APPROVAL, HitlDecision.APPROVED));
	}

	public TravelWorkflowResponse approveBooking(String workflowId) {
		requirePending(workflowId, HitlStage.FINAL_BOOKING);
		hitlStore.markDecided(workflowId, true);
		return resume(workflowId, Map.of(TravelWorkflowState.FINAL_APPROVAL, HitlDecision.APPROVED));
	}

	public TravelWorkflowResponse stepBack(String workflowId) {
		var state = requireState(workflowId);
		com.hs.travel_agent.domain.WorkflowStage stage = stepBackStage(state);
		var updates = new HashMap<String, Object>();
		String checkpointNode;
		switch (stage) {
			case AWAITING_FINAL_BOOKING_APPROVAL -> {
				if (Boolean.TRUE.equals(state.hotelWanted()) && state.selectedHotel() != null) {
					updates.put(TravelWorkflowState.PENDING_HITL, HitlStage.HOTEL);
					updates.put(TravelWorkflowState.STAGE, com.hs.travel_agent.domain.WorkflowStage.AWAITING_HOTEL_APPROVAL);
					updates.put(TravelWorkflowState.FINAL_APPROVAL, HitlDecision.PENDING);
					updates.put(TravelWorkflowState.INVOICE, null);
					checkpointNode = TravelWorkflowGraphFactory.NODE_HOTEL_APPROVAL;
				} else {
					throw new IllegalStateException("Use cancel to abandon this booking");
				}
			}
			case AWAITING_HOTEL_APPROVAL -> {
				updates.put(TravelWorkflowState.PENDING_HITL, HitlStage.HOTEL_REQUIREMENTS);
				updates.put(TravelWorkflowState.STAGE, com.hs.travel_agent.domain.WorkflowStage.AWAITING_HOTEL_REQUIREMENTS);
				updates.put(TravelWorkflowState.HOTEL_APPROVAL, HitlDecision.PENDING);
				updates.put(TravelWorkflowState.HOTEL_OPTIONS, null);
				updates.put(TravelWorkflowState.SELECTED_HOTEL, null);
				updates.put(TravelWorkflowState.HOTEL_REQUIREMENTS_APPROVAL, HitlDecision.PENDING);
				updates.put(TravelWorkflowState.STEP_SUMMARY, null);
				checkpointNode = TravelWorkflowGraphFactory.NODE_HOTEL_REQUIREMENTS;
			}
			case AWAITING_HOTEL_REQUIREMENTS -> {
				updates.put(TravelWorkflowState.PENDING_HITL, HitlStage.HOTEL_OPT_IN);
				updates.put(TravelWorkflowState.STAGE, com.hs.travel_agent.domain.WorkflowStage.AWAITING_HOTEL_OPT_IN);
				updates.put(TravelWorkflowState.HOTEL_REQUIREMENTS_APPROVAL, HitlDecision.PENDING);
				updates.put(TravelWorkflowState.STEP_SUMMARY, null);
				checkpointNode = TravelWorkflowGraphFactory.NODE_HOTEL_OPT_IN;
			}
			case AWAITING_HOTEL_OPT_IN -> {
				updates.put(TravelWorkflowState.PENDING_HITL, HitlStage.FLIGHT);
				updates.put(TravelWorkflowState.STAGE, com.hs.travel_agent.domain.WorkflowStage.AWAITING_FLIGHT_APPROVAL);
				updates.put(TravelWorkflowState.HOTEL_OPT_IN_APPROVAL, HitlDecision.PENDING);
				updates.put(TravelWorkflowState.HOTEL_WANTED, null);
				updates.put(TravelWorkflowState.HOTEL_REQUIREMENTS_APPROVAL, HitlDecision.PENDING);
				updates.put(TravelWorkflowState.HOTEL_APPROVAL, HitlDecision.PENDING);
				updates.put(TravelWorkflowState.HOTEL_OPTIONS, null);
				updates.put(TravelWorkflowState.SELECTED_HOTEL, null);
				updates.put(TravelWorkflowState.INVOICE, null);
				checkpointNode = TravelWorkflowGraphFactory.NODE_FLIGHT_APPROVAL;
			}
			case AWAITING_FLIGHT_APPROVAL -> throw new IllegalStateException("Use the UI to edit your trip request");
			default -> throw new IllegalStateException("Cannot go back from this step");
		}
		return patchCheckpointAndReturn(workflowId, updates, checkpointNode);
	}

	public TravelWorkflowResponse cancel(String workflowId, String reason) {
		var stage = requireState(workflowId).pendingHitl();
		if (stage == null) {
			throw new IllegalStateException("Workflow is not awaiting approval");
		}
		hitlStore.markDecided(workflowId, false);
		var updates = new HashMap<String, Object>();
		updates.put(stage.approvalStateKey(), HitlDecision.REJECTED);
		if (StringUtils.hasText(reason)) {
			updates.put(TravelWorkflowState.ERROR_MESSAGE, reason.trim());
		}
		return resume(workflowId, updates);
	}

	public TravelWorkflowResponse invoice(String workflowId) {
		return getStatus(workflowId);
	}

	public List<WorkflowListItem> listRecent(int limit) {
		return hitlStore.listRecent(limit);
	}

	private void requirePending(String workflowId, HitlStage expected) {
		HitlStage pending = requireState(workflowId).pendingHitl();
		if (pending != expected) {
			throw new IllegalStateException("Expected step " + expected + " but was " + pending);
		}
	}

	private TravelWorkflowResponse resume(String workflowId, Map<String, Object> updates) {
		return run(GraphInput.resume(Map.of()), workflowId, updates);
	}

	private TravelWorkflowResponse patchCheckpointAndReturn(
			String workflowId,
			Map<String, Object> updates,
			String nodeBeforeInterrupt) {
		patchCheckpoint(workflowId, updates, nodeBeforeInterrupt);
		return getStatus(workflowId);
	}

	private void patchCheckpoint(String workflowId, Map<String, Object> updates, String nodeBeforeInterrupt) {
		try {
			CompiledGraph<TravelWorkflowState> graph = graphFactory.compiledGraph();
			RunnableConfig config = RunnableConfig.builder().threadId(workflowId).build();
			config = graph.updateState(config, updates, nodeBeforeInterrupt);
			TravelWorkflowState state = graph.stateOf(config)
					.orElseThrow(() -> new IllegalArgumentException("Workflow not found: " + workflowId))
					.state();
			persistInterruptState(config, graph, state);
			syncHitlStore(workflowId, state);
		} catch (GraphStateException e) {
			throw new IllegalStateException("Could not rewind workflow: " + rootMessage(e), e);
		} catch (Exception e) {
			throw new IllegalStateException("Could not rewind workflow: " + e.getMessage(), e);
		}
	}

	private void persistInterruptState(
			RunnableConfig config,
			CompiledGraph<TravelWorkflowState> graph,
			TravelWorkflowState state) {
		try {
			graph.updateState(config, state.data(), null);
		} catch (Exception ex) {
			throw new IllegalStateException("Could not persist workflow at HITL pause: " + ex.getMessage(), ex);
		}
	}

	private void syncHitlStore(String workflowId, TravelWorkflowState state) {
		if (state.pendingHitl() != null) {
			hitlStore.savePending(workflowId, workflowId, state.pendingHitl(), hitlContext(state));
		}
	}

	private void syncTerminalWorkflow(String workflowId, TravelWorkflowState state) {
		var stage = state.stage();
		if (stage == com.hs.travel_agent.domain.WorkflowStage.COMPLETED
				|| stage == com.hs.travel_agent.domain.WorkflowStage.CANCELLED
				|| stage == com.hs.travel_agent.domain.WorkflowStage.FAILED) {
			hitlStore.recordFinished(workflowId, hitlContext(state), stage);
		}
	}

	private static com.hs.travel_agent.domain.WorkflowStage stepBackStage(TravelWorkflowState state) {
		if (state.pendingHitl() == HitlStage.HOTEL) {
			return com.hs.travel_agent.domain.WorkflowStage.AWAITING_HOTEL_APPROVAL;
		}
		var stage = state.stage();
		if (stage == com.hs.travel_agent.domain.WorkflowStage.AWAITING_HOTEL_REQUIREMENTS) {
			var hotels = state.hotelOptions();
			if (hotels != null && !hotels.isEmpty()) {
				return com.hs.travel_agent.domain.WorkflowStage.AWAITING_HOTEL_APPROVAL;
			}
		}
		return stage;
	}

	private static void resetDownstreamAfterFlightEdit(Map<String, Object> updates) {
		updates.put(TravelWorkflowState.FLIGHT_APPROVAL, HitlDecision.PENDING);
		updates.put(TravelWorkflowState.SELECTED_FLIGHT, null);
		updates.put(TravelWorkflowState.FLIGHT_OPTIONS, null);
		updates.put(TravelWorkflowState.HOTEL_OPT_IN_APPROVAL, HitlDecision.PENDING);
		updates.put(TravelWorkflowState.HOTEL_REQUIREMENTS_APPROVAL, HitlDecision.PENDING);
		updates.put(TravelWorkflowState.HOTEL_APPROVAL, HitlDecision.PENDING);
		updates.put(TravelWorkflowState.HOTEL_WANTED, null);
		updates.put(TravelWorkflowState.HOTEL_OPTIONS, null);
		updates.put(TravelWorkflowState.SELECTED_HOTEL, null);
		updates.put(TravelWorkflowState.INVOICE, null);
		updates.put(TravelWorkflowState.FINAL_APPROVAL, HitlDecision.PENDING);
		updates.put(TravelWorkflowState.STEP_SUMMARY, null);
	}

	private TravelWorkflowResponse run(GraphInput input, String workflowId) {
		return run(input, workflowId, null);
	}

	private TravelWorkflowResponse run(GraphInput input, String workflowId, Map<String, Object> stateUpdates) {
		try {
			CompiledGraph<TravelWorkflowState> graph = graphFactory.compiledGraph();
			RunnableConfig config = RunnableConfig.builder().threadId(workflowId).build();
			if (stateUpdates != null && !stateUpdates.isEmpty()) {
				try {
					config = graph.updateState(config, stateUpdates, null);
				} catch (Exception ex) {
					throw new IllegalStateException("Could not update workflow state: " + ex.getMessage(), ex);
				}
			}
			GraphResult result = graph.invokeSync(input, config);
			if (result.isInterruptionMetadata()) {
				TravelWorkflowState state = result.<TravelWorkflowState>asInterruptionMetadata().state();
				persistInterruptState(config, graph, state);
				syncHitlStore(workflowId, state);
				return TravelWorkflowResponse.from(state);
			}
			TravelWorkflowState finalState = result.asState();
			if (finalState == null) {
				throw new IllegalStateException("Workflow returned empty state");
			}
			syncTerminalWorkflow(workflowId, finalState);
			return TravelWorkflowResponse.from(finalState);
		} catch (GraphStateException e) {
			throw new IllegalStateException("Travel workflow graph error: " + rootMessage(e), e);
		}
	}

	private static String rootMessage(Throwable ex) {
		Throwable c = ex;
		while (c.getCause() != null) {
			c = c.getCause();
		}
		String msg = c.getMessage();
		return msg != null ? msg : ex.getMessage();
	}

	private static String hitlContext(TravelWorkflowState state) {
		var req = state.requirements();
		String route = TravelCatalog.displayName(req.sourceCity()) + " → "
				+ TravelCatalog.displayName(req.destinationCity());
		return route + "|" + state.stage().name();
	}

	private TravelWorkflowState requireState(String workflowId) {
		return loadState(workflowId)
				.orElseThrow(() -> new IllegalArgumentException("Workflow not found: " + workflowId));
	}

	private Optional<TravelWorkflowState> loadState(String workflowId) {
		try {
			return graphFactory.compiledGraph()
					.stateOf(RunnableConfig.builder().threadId(workflowId).build())
					.map(StateSnapshot::state);
		} catch (GraphStateException e) {
			throw new IllegalStateException(e);
		}
	}

	private static TravelRequirements toRequirements(TravelStartRequest request) {
		String source = TravelCatalog.find(request.sourceCity()).map(TravelCatalog.City::name).orElse(request.sourceCity());
		String destination = TravelCatalog.find(request.destinationCity()).map(TravelCatalog.City::name)
				.orElse(request.destinationCity());
		TravelCatalog.validateRoute(source, destination);
		if (request.departureDate() == null) {
			throw new IllegalArgumentException("Departure date is required");
		}
		return new TravelRequirements(
				source,
				destination,
				request.departureDate(),
				request.returnDate(),
				request.passengers() > 0 ? request.passengers() : 1,
				request.rooms() > 0 ? request.rooms() : 1,
				request.travelClass() != null ? request.travelClass() : TravelClass.ECONOMY,
				request.maxBudgetInr(),
				request.minHotelRating(),
				null,
				request.maxStops());
	}
}