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
import com.hs.sequentialworkflow.api.dto.QaRunRequest;
import com.hs.sequentialworkflow.api.dto.QaRunResponse;
import com.hs.sequentialworkflow.api.dto.TemperatureRunRequest;
import com.hs.sequentialworkflow.api.dto.TemperatureRunResponse;
import com.hs.sequentialworkflow.workflow.SequentialWorkflowService;

@RestController
@RequestMapping("/api/workflows")
public class SequentialWorkflowController {

	private final SequentialWorkflowService workflowService;

	public SequentialWorkflowController(SequentialWorkflowService workflowService) {
		this.workflowService = workflowService;
	}

	@PostMapping("/temperature")
	@ResponseStatus(HttpStatus.CREATED)
	public TemperatureRunResponse temperature(@RequestBody TemperatureRunRequest request) throws GraphStateException {
		return workflowService.runTemperature(request.tempCelsius());
	}

	@PostMapping("/qa")
	@ResponseStatus(HttpStatus.CREATED)
	public QaRunResponse qa(@RequestBody QaRunRequest request) throws GraphStateException {
		return workflowService.runQa(request.question());
	}

	@PostMapping("/blog")
	@ResponseStatus(HttpStatus.CREATED)
	public BlogRunResponse blog(@RequestBody BlogRunRequest request) throws GraphStateException {
		return workflowService.runBlog(request.title());
	}
}