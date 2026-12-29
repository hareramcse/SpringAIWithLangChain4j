package com.hs.travel_agent.workflow;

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

import com.hs.travel_agent.api.SimpleTripParser;
import com.hs.travel_agent.api.dto.TravelStartRequest;
import com.hs.travel_agent.api.dto.TravelWorkflowResponse;
import com.hs.travel_agent.api.dto.WorkflowListItem;
import com.hs.travel_agent.domain.HitlDecision;
import com.hs.travel_agent.domain.TravelCatalog;
import com.hs.travel_agent.domain.TravelRequirements;
import com.hs.travel_agent.hitl.TravelHitlStore;

@Service
public class TravelWorkflowService {

	private final TravelWorkflowGraphFactory graphFactory;
	private final TravelHitlStore hitlStore;

	public TravelWorkflowService(TravelWorkflowGraphFactory graphFactory, TravelHitlStore hitlStore) {
		this.graphFactory = graphFactory;
		this.hitlStore = hitlStore;
	}

	public TravelWorkflowResponse start(TravelStartRequest request) {
		String workflowId = UUID.randomUUID().toString();
		var init = new HashMap<String, Object>();
		init.put(TravelWorkflowState.WORKFLOW_ID, workflowId);
		init.put(TravelWorkflowState.REQUIREMENTS, toRequirements(request));
		init.put(TravelWorkflowState.FLIGHT_APPROVAL, HitlDecision.PENDING);
		init.put(TravelWorkflowState.HOTEL_APPROVAL, HitlDecision.PENDING);
		init.put(TravelWorkflowState.FINAL_APPROVAL, HitlDecision.PENDING);
		init.put(TravelWorkflowState.STARTED_AT_MS, System.currentTimeMillis());
		return run(GraphInput.args(init), workflowId);
	}

	public TravelWorkflowResponse getStatus(String workflowId) {
		return TravelWorkflowResponse.from(requireState(workflowId));
	}

	public TravelWorkflowResponse approveFlight(String workflowId, String flightId) {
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

	public TravelWorkflowResponse approveHotel(String workflowId, String hotelId, String roomType) {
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
		hitlStore.markDecided(workflowId, true);
		return resume(workflowId, Map.of(TravelWorkflowState.FINAL_APPROVAL, HitlDecision.APPROVED));
	}

	public TravelWorkflowResponse reject(String workflowId, String reason) {
		var state = requireState(workflowId);
		var stage = state.pendingHitl();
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

	private TravelWorkflowResponse resume(String workflowId, Map<String, Object> updates) {
		return run(GraphInput.resume(updates), workflowId);
	}

	private TravelWorkflowResponse run(GraphInput input, String workflowId) {
		try {
			CompiledGraph<TravelWorkflowState> graph = graphFactory.compiledGraph();
			RunnableConfig config = RunnableConfig.builder().threadId(workflowId).build();
			GraphResult result = graph.invokeSync(input, config);
			if (result.isInterruptionMetadata()) {
				TravelWorkflowState state = result.<TravelWorkflowState>asInterruptionMetadata().state();
				if (state.pendingHitl() != null) {
					hitlStore.savePending(workflowId, workflowId, state.pendingHitl(), hitlContext(state));
				}
				return TravelWorkflowResponse.from(state);
			}
			TravelWorkflowState finalState = result.asState();
			if (finalState == null) {
				throw new IllegalStateException("Workflow returned empty state");
			}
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
		String source = request.sourceCity();
		String destination = request.destinationCity();
		var hint = SimpleTripParser.route(request.tripNotes());
		if (hint.isPresent()) {
			if (!StringUtils.hasText(source)) {
				source = hint.get().sourceCity();
			}
			if (!StringUtils.hasText(destination)) {
				destination = hint.get().destinationCity();
			}
		}
		source = TravelCatalog.find(source).map(TravelCatalog.City::name).orElse(source);
		destination = TravelCatalog.find(destination).map(TravelCatalog.City::name).orElse(destination);
		TravelCatalog.validateRoute(source, destination);
		return new TravelRequirements(
				source,
				destination,
				request.departureDate(),
				request.returnDate(),
				request.passengers(),
				request.rooms(),
				request.travelClass(),
				request.maxBudgetInr(),
				request.minHotelRating(),
				request.maxStops());
	}
}