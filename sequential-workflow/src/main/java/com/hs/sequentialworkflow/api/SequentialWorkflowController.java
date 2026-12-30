package com.hs.sequentialworkflow.api;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hs.sequentialworkflow.api.dto.BlogRunRequest;
import com.hs.sequentialworkflow.api.dto.BlogRunResponse;
import com.hs.sequentialworkflow.workflow.SequentialWorkflowService;

@RestController
@RequestMapping("/api/blog")
public class SequentialWorkflowController {

	private final SequentialWorkflowService workflowService;

	public SequentialWorkflowController(SequentialWorkflowService workflowService) {
		this.workflowService = workflowService;
	}

	@PostMapping("/run")
	@ResponseStatus(HttpStatus.CREATED)
	public BlogRunResponse run(@RequestBody BlogRunRequest request) throws GraphStateException {
		return workflowService.runBlog(request);
	}
}