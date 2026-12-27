package com.hs.research.app.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hs.research.app.service.WorkflowApplicationService;
import com.hs.research.common.dto.WorkflowRunAccepted;
import com.hs.research.workflow.service.ResumableWorkflowService;
import com.hs.research.workflow.workflow.WorkflowAuditEntry;
import com.hs.research.workflow.workflow.WorkflowExecution;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Database-tracked research runs (audit trail); pipeline matches /api/research. */
@Slf4j
@RestController
@RequestMapping("/api/workflow")
@RequiredArgsConstructor
public class WorkflowController {

	private final WorkflowApplicationService workflowApplicationService;
	private final ResumableWorkflowService legacyWorkflowService;

	/** Async start — poll {@code GET /api/research/runs/{runId}} for live agent phase and result. */
	@PostMapping("/runs")
	public ResponseEntity<WorkflowRunAccepted> startWorkflowRun(@Valid @RequestBody WorkflowRunRequest request) {
		log.info("Starting durable workflow for: '{}'", request.question());
		return ResponseEntity.accepted().body(
				workflowApplicationService.startAsync(request.question(), request.effectiveSkipCache()));
	}

	@PostMapping("/{id}/resume-run")
	public ResponseEntity<WorkflowRunAccepted> resumeWorkflowRun(@PathVariable Long id) {
		log.info("Resuming durable workflow: {}", id);
		return ResponseEntity.accepted().body(workflowApplicationService.resumeAsync(id));
	}

	@GetMapping("/{id}")
	public ResponseEntity<?> getWorkflow(@PathVariable Long id) {
		WorkflowExecution execution = workflowApplicationService.getWorkflow(id);
		if (execution == null) {
			return ResponseEntity.notFound().build();
		}
		String activeRunId = workflowApplicationService.activeRunId(id);
		return ResponseEntity.ok(Map.of(
				"workflow", execution,
				"activeRunId", activeRunId != null ? activeRunId : ""));
	}

	@GetMapping("/{id}/audit")
	public ResponseEntity<List<WorkflowAuditEntry>> getAuditTrail(@PathVariable Long id) {
		return ResponseEntity.ok(workflowApplicationService.getAudit(id));
	}

	/** Legacy synchronous start (orchestrator only — prefer {@code POST /runs}). */
	@PostMapping("/start")
	public ResponseEntity<?> startWorkflowLegacy(@Valid @RequestBody WorkflowRunRequest request) {
		return ResponseEntity.ok(legacyWorkflowService.start(request.question()));
	}

	@PostMapping("/{id}/resume")
	public ResponseEntity<?> resumeWorkflowLegacy(@PathVariable Long id) {
		return ResponseEntity.ok(legacyWorkflowService.resume(id));
	}

	@GetMapping("/{id}/status")
	public ResponseEntity<?> getStatusLegacy(@PathVariable Long id) {
		WorkflowExecution execution = legacyWorkflowService.getStatus(id);
		if (execution == null) {
			return ResponseEntity.notFound().build();
		}
		return ResponseEntity.ok(execution);
	}

	public record WorkflowRunRequest(@NotBlank String question, Boolean skipCache) {
		public boolean effectiveSkipCache() {
			return skipCache != null && skipCache;
		}
	}
}