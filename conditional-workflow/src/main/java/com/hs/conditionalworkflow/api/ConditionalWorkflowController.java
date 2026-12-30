package com.hs.conditionalworkflow.api;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hs.conditionalworkflow.api.dto.ModerationRunRequest;
import com.hs.conditionalworkflow.api.dto.ModerationRunResponse;
import com.hs.conditionalworkflow.workflow.ConditionalWorkflowService;

@RestController
@RequestMapping("/api/moderation")
public class ConditionalWorkflowController {

	private final ConditionalWorkflowService workflowService;

	public ConditionalWorkflowController(ConditionalWorkflowService workflowService) {
		this.workflowService = workflowService;
	}

	@PostMapping("/run")
	@ResponseStatus(HttpStatus.CREATED)
	public ModerationRunResponse run(@RequestBody ModerationRunRequest request) throws GraphStateException {
		return workflowService.runModeration(request);
	}
}