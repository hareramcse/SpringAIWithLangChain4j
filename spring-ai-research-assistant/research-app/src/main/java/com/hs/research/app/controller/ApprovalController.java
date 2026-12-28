package com.hs.research.app.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hs.research.agents.agent.HumanApprovalGate;
import com.hs.research.agents.agent.HumanApprovalGate.PendingApproval;
import com.hs.research.agents.service.OrchestratorService;
import com.hs.research.agents.service.OrchestratorService.OrchestratorResult;
import com.hs.research.agents.service.OrchestratorService.PipelineMetadata;
import com.hs.research.app.hitl.WorkflowHitlCompletionService;
import com.hs.research.app.service.ResearchRunRegistry;
import com.hs.research.common.dto.ResearchResponse;
import com.hs.research.common.observability.ResearchObservability;

@RestController
@RequestMapping("/api/approvals")
public class ApprovalController {

	private final HumanApprovalGate approvalGate;
	private final OrchestratorService orchestratorService;
	private final WorkflowHitlCompletionService workflowHitlCompletionService;
	private final ResearchRunRegistry runRegistry;
	private final ResearchObservability observability;

	public ApprovalController(
			HumanApprovalGate approvalGate,
			OrchestratorService orchestratorService,
			WorkflowHitlCompletionService workflowHitlCompletionService,
			ResearchRunRegistry runRegistry,
			ResearchObservability observability) {
		this.approvalGate = approvalGate;
		this.orchestratorService = orchestratorService;
		this.workflowHitlCompletionService = workflowHitlCompletionService;
		this.runRegistry = runRegistry;
		this.observability = observability != null ? observability : ResearchObservability.NOOP;
	}

	@GetMapping
	public ResponseEntity<Map<String, PendingApproval>> getAllPending() {
		return ResponseEntity.ok(approvalGate.getAllPending());
	}

	@GetMapping("/{pipelineId}")
	public ResponseEntity<?> getStatus(@PathVariable String pipelineId) {
		PendingApproval approval = approvalGate.getStatus(pipelineId);
		if (approval == null) {
			return ResponseEntity.notFound().build();
		}
		return ResponseEntity.ok(approval);
	}

	@PostMapping("/{pipelineId}/decide")
	public ResponseEntity<?> decide(
			@PathVariable String pipelineId,
			@RequestBody DecisionRequest request) {
		PendingApproval pending = approvalGate.getStatus(pipelineId);
		if (pending == null) {
			return ResponseEntity.notFound().build();
		}
		if (!StringUtils.hasText(pending.graphThreadId())) {
			PendingApproval decided = approvalGate.decide(
					pipelineId, request.approved(), request.feedback());
			return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
					"error",
					"No LangGraph checkpoint for this approval — start the question via POST /api/research/runs "
							+ "(or workflow mode) so reject can run corrective RAG.",
					"approval",
					decided));
		}
		String runId = orchestratorService.resolveRunIdForGraphThread(pending.graphThreadId()).orElse(null);
		if (runId != null) {
			runRegistry.markInProgress(runId, "HITL_RESUME");
			if (!request.approved()) {
				runRegistry.markInProgress(runId, "RAG_CORRECT");
			}
		}
		observability.onHitlDecision();
		OrchestratorResult pipelineResult = orchestratorService.resumeHumanApproval(
				pipelineId, request.approved(), request.feedback());
		PendingApproval decided = approvalGate.getStatus(pipelineId);
		workflowHitlCompletionService.completeWorkflowAfterHitl(pending.graphThreadId(), pipelineResult);
		if (runId != null) {
			ResearchResponse runResponse = toResearchResponse(pipelineResult);
			if ("AWAITING_APPROVAL".equals(pipelineResult.status())) {
				runRegistry.completeAwaitingApproval(runId, runResponse);
			} else {
				runRegistry.complete(runId, runResponse);
			}
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("approval", decided);
		body.put("pipelineStatus", pipelineResult.status());
		body.put("report", pipelineResult.report() != null ? pipelineResult.report() : "");
		if ("AWAITING_APPROVAL".equals(pipelineResult.status())) {
			body.put("approvalPipelineId", pipelineResult.approvalPipelineId());
		}
		if (runId != null) {
			body.put("runId", runId);
		}
		return ResponseEntity.ok(body);
	}

	private static ResearchResponse toResearchResponse(OrchestratorResult result) {
		PipelineMetadata meta = result.metadata();
		ResearchResponse.Metadata metadata = meta != null
				? new ResearchResponse.Metadata(
						"FULL_PIPELINE",
						"miss",
						"—",
						meta.totalAgentCalls(),
						meta.durationMs(),
						0,
						0,
						0.0)
				: null;
		return new ResearchResponse(
				result.status(),
				result.report(),
				result.review(),
				result.researchBrief(),
				null,
				metadata,
				result.approvalPipelineId(),
				null);
	}

	public record DecisionRequest(boolean approved, String feedback) {}
}