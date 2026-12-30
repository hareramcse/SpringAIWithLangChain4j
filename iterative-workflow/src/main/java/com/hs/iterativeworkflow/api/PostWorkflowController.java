package com.hs.iterativeworkflow.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hs.iterativeworkflow.api.dto.PostRunRequest;
import com.hs.iterativeworkflow.api.dto.PostWorkflowResponse;
import com.hs.iterativeworkflow.workflow.PostWorkflowService;

@RestController
@RequestMapping("/api/posts")
public class PostWorkflowController {

	private final PostWorkflowService workflowService;

	public PostWorkflowController(PostWorkflowService workflowService) {
		this.workflowService = workflowService;
	}

	@PostMapping("/run")
	@ResponseStatus(HttpStatus.CREATED)
	public PostWorkflowResponse run(@RequestBody PostRunRequest request) {
		return workflowService.run(request);
	}
}