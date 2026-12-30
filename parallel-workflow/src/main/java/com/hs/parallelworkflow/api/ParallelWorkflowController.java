package com.hs.parallelworkflow.api;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hs.parallelworkflow.api.dto.EssayRunRequest;
import com.hs.parallelworkflow.api.dto.EssayRunResponse;
import com.hs.parallelworkflow.workflow.ParallelWorkflowService;

@RestController
@RequestMapping("/api/essay")
public class ParallelWorkflowController {

	private final ParallelWorkflowService workflowService;

	public ParallelWorkflowController(ParallelWorkflowService workflowService) {
		this.workflowService = workflowService;
	}

	@PostMapping("/run")
	@ResponseStatus(HttpStatus.CREATED)
	public EssayRunResponse run(@RequestBody EssayRunRequest request) throws GraphStateException {
		return workflowService.runEssay(request);
	}
}