package com.hs.travel_agent.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hs.travel_agent.api.dto.StartTripRequest;
import com.hs.travel_agent.api.dto.TravelStepRequest;
import com.hs.travel_agent.api.dto.TravelWorkflowResponse;
import com.hs.travel_agent.workflow.TravelWorkflowService;

/**
 * Minimal REST surface for the learning demo:
 * start → poll status → step (all HITL actions).
 */
@RestController
@RequestMapping("/api/travel")
public class TravelWorkflowController {

	private final TravelWorkflowService workflowService;

	public TravelWorkflowController(TravelWorkflowService workflowService) {
		this.workflowService = workflowService;
	}

	@PostMapping("/start")
	@ResponseStatus(HttpStatus.CREATED)
	public TravelWorkflowResponse start(@RequestBody StartTripRequest request) {
		String notes = request != null ? request.tripNotes() : null;
		return workflowService.startFromNotes(notes);
	}

	@GetMapping("/{workflowId}")
	public TravelWorkflowResponse status(@PathVariable String workflowId) {
		return workflowService.getStatus(workflowId);
	}

	@PostMapping("/{workflowId}/step")
	public TravelWorkflowResponse step(
			@PathVariable String workflowId,
			@RequestBody TravelStepRequest request) {
		return workflowService.step(workflowId, request);
	}
}