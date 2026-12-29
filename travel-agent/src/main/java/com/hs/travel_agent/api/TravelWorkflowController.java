package com.hs.travel_agent.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hs.travel_agent.api.dto.FlightApprovalRequest;
import com.hs.travel_agent.api.dto.HotelApprovalRequest;
import com.hs.travel_agent.api.dto.HotelOptInRequest;
import com.hs.travel_agent.api.dto.HotelRequirementsRequest;
import com.hs.travel_agent.api.dto.ParseTripRequest;
import com.hs.travel_agent.api.dto.RejectRequest;
import com.hs.travel_agent.api.dto.StartTripRequest;
import com.hs.travel_agent.api.dto.TravelStartRequest;
import com.hs.travel_agent.api.dto.TravelWorkflowResponse;
import com.hs.travel_agent.api.dto.WorkflowListItem;
import com.hs.travel_agent.llm.TripParseResult;
import com.hs.travel_agent.workflow.TravelWorkflowService;

import java.util.List;

@RestController
@RequestMapping("/api/travel")
public class TravelWorkflowController {

	private final TravelWorkflowService workflowService;

	public TravelWorkflowController(TravelWorkflowService workflowService) {
		this.workflowService = workflowService;
	}

	@GetMapping("/recent")
	public List<WorkflowListItem> recent() {
		return workflowService.listRecent(15);
	}

	/** Optional: inspect parse result without starting a workflow. */
	@PostMapping("/parse-trip")
	public TripParseResult parseTrip(@RequestBody ParseTripRequest request) {
		String message = request != null ? request.message() : null;
		TripParseResult parsed = workflowService.parseTripDescription(message);
		if (parsed == null) {
			throw new IllegalArgumentException("Message is required");
		}
		return parsed;
	}

	@PostMapping("/start")
	@ResponseStatus(HttpStatus.CREATED)
	public TravelWorkflowResponse start(@RequestBody StartTripRequest request) {
		String notes = request != null ? request.tripNotes() : null;
		return workflowService.startFromNotes(notes);
	}

	@PostMapping("/{workflowId}/research")
	public TravelWorkflowResponse research(
			@PathVariable String workflowId,
			@RequestBody StartTripRequest request) {
		String notes = request != null ? request.tripNotes() : null;
		return workflowService.researchFromNotes(workflowId, notes);
	}

	@GetMapping("/{workflowId}")
	public TravelWorkflowResponse status(@PathVariable String workflowId) {
		return workflowService.getStatus(workflowId);
	}

	@PostMapping("/{workflowId}/flight/approve")
	public TravelWorkflowResponse approveFlight(
			@PathVariable String workflowId,
			@RequestBody FlightApprovalRequest request) {
		return workflowService.approveFlight(workflowId, request.flightId());
	}

	@PostMapping("/{workflowId}/hotel/opt-in")
	public TravelWorkflowResponse hotelOptIn(
			@PathVariable String workflowId,
			@RequestBody HotelOptInRequest request) {
		return workflowService.respondHotelOptIn(workflowId, request);
	}

	@PostMapping("/{workflowId}/hotel/requirements")
	public TravelWorkflowResponse hotelRequirements(
			@PathVariable String workflowId,
			@RequestBody HotelRequirementsRequest request) {
		return workflowService.submitHotelRequirements(workflowId, request);
	}

	@PostMapping("/{workflowId}/hotel/approve")
	public TravelWorkflowResponse approveHotel(
			@PathVariable String workflowId,
			@RequestBody HotelApprovalRequest request) {
		return workflowService.approveHotel(workflowId, request.hotelId(), request.roomType());
	}

	@PostMapping("/{workflowId}/booking/approve")
	public TravelWorkflowResponse approveBooking(@PathVariable String workflowId) {
		return workflowService.approveBooking(workflowId);
	}

	@PostMapping("/{workflowId}/back")
	public TravelWorkflowResponse stepBack(@PathVariable String workflowId) {
		return workflowService.stepBack(workflowId);
	}

	@PostMapping("/{workflowId}/cancel")
	public TravelWorkflowResponse cancel(
			@PathVariable String workflowId,
			@RequestBody(required = false) RejectRequest request) {
		String reason = request != null ? request.reason() : null;
		return workflowService.cancel(workflowId, reason);
	}

	@GetMapping("/{workflowId}/invoice")
	public TravelWorkflowResponse invoice(@PathVariable String workflowId) {
		return workflowService.invoice(workflowId);
	}
}