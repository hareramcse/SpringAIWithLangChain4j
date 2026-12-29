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
import com.hs.travel_agent.api.dto.WorkflowListItem;
import com.hs.travel_agent.domain.TravelCatalog;
import com.hs.travel_agent.api.dto.HotelApprovalRequest;
import com.hs.travel_agent.api.dto.RejectRequest;
import com.hs.travel_agent.api.dto.TravelStartRequest;
import com.hs.travel_agent.api.dto.TravelWorkflowResponse;
import com.hs.travel_agent.workflow.TravelWorkflowService;

import java.util.List;

@RestController
@RequestMapping("/api/travel")
public class TravelWorkflowController {

	private final TravelWorkflowService workflowService;

	public TravelWorkflowController(TravelWorkflowService workflowService) {
		this.workflowService = workflowService;
	}

	@GetMapping("/cities")
	public List<TravelCatalog.City> cities() {
		return TravelCatalog.cities();
	}

	@GetMapping("/recent")
	public List<WorkflowListItem> recent() {
		return workflowService.listRecent(15);
	}

	@PostMapping("/start")
	@ResponseStatus(HttpStatus.CREATED)
	public TravelWorkflowResponse start(@RequestBody TravelStartRequest request) {
		return workflowService.start(request);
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

	@PostMapping("/{workflowId}/reject")
	public TravelWorkflowResponse reject(
			@PathVariable String workflowId,
			@RequestBody(required = false) RejectRequest request) {
		String reason = request != null ? request.reason() : null;
		return workflowService.reject(workflowId, reason);
	}

	@GetMapping("/{workflowId}/invoice")
	public TravelWorkflowResponse invoice(@PathVariable String workflowId) {
		return workflowService.invoice(workflowId);
	}
}