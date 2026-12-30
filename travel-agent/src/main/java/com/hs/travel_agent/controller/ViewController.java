package com.hs.travel_agent.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.hs.travel_agent.api.dto.TravelWorkflowResponse;
import com.hs.travel_agent.workflow.TravelWorkflowService;

@Controller
public class ViewController {

	private final TravelWorkflowService workflowService;

	public ViewController(TravelWorkflowService workflowService) {
		this.workflowService = workflowService;
	}

	@GetMapping("/")
	public String home() {
		return "travel";
	}

	@GetMapping("/travel/{workflowId}/invoice")
	public String invoice(@PathVariable String workflowId, Model model) {
		TravelWorkflowResponse trip = workflowService.getStatus(workflowId);
		model.addAttribute("trip", trip);
		return "invoice";
	}
}