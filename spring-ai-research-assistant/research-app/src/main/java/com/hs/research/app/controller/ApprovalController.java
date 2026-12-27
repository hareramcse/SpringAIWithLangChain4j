package com.hs.research.app.controller;

import java.util.LinkedHashMap;
import java.util.Map;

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
import com.hs.research.app.hitl.WorkflowHitlCompletionService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/approvals")
@RequiredArgsConstructor
public class ApprovalController {

	private final HumanApprovalGate approvalGate;
	private final OrchestratorService orchestratorService;
	private final WorkflowHitlCompletionService workflowHitlCompletionService;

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
			return ResponseEntity.ok(Map.of("approval", decided));
		}
		OrchestratorResult pipelineResult = orchestratorService.resumeHumanApproval(
				pipelineId, request.approved(), request.feedback());
		PendingApproval decided = approvalGate.getStatus(pipelineId);
		workflowHitlCompletionService.completeWorkflowAfterHitl(pending.graphThreadId(), pipelineResult);
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("approval", decided);
		body.put("pipelineStatus", pipelineResult.status());
		body.put("report", pipelineResult.report() != null ? pipelineResult.report() : "");
		if ("AWAITING_APPROVAL".equals(pipelineResult.status())) {
			body.put("approvalPipelineId", pipelineResult.approvalPipelineId());
		}
		return ResponseEntity.ok(body);
	}

	public record DecisionRequest(boolean approved, String feedback) {}
}