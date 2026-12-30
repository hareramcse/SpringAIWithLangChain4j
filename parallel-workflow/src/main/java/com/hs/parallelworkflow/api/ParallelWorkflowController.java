package com.hs.parallelworkflow.api;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hs.parallelworkflow.api.dto.EmployeeRunRequest;
import com.hs.parallelworkflow.api.dto.EmployeeRunResponse;
import com.hs.parallelworkflow.api.dto.EssayRunRequest;
import com.hs.parallelworkflow.api.dto.EssayRunResponse;
import com.hs.parallelworkflow.workflow.ParallelWorkflowService;

@RestController
@RequestMapping("/api/workflows")
public class ParallelWorkflowController {

	private final ParallelWorkflowService workflowService;

	public ParallelWorkflowController(ParallelWorkflowService workflowService) {
		this.workflowService = workflowService;
	}

	@PostMapping("/employee")
	@ResponseStatus(HttpStatus.CREATED)
	public EmployeeRunResponse employee(@RequestBody EmployeeRunRequest request) throws GraphStateException {
		return workflowService.runEmployee(request);
	}

	@PostMapping("/essay")
	@ResponseStatus(HttpStatus.CREATED)
	public EssayRunResponse essay(@RequestBody EssayRunRequest request) throws GraphStateException {
		return workflowService.runEssay(request);
	}
}