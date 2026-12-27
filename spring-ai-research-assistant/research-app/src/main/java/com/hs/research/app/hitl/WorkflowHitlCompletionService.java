package com.hs.research.app.hitl;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.hs.research.agents.service.OrchestratorService.OrchestratorResult;
import com.hs.research.workflow.workflow.WorkflowState;
import com.hs.research.workflow.workflow.WorkflowStateMachine;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Updates durable workflow rows after human approval resumes the LangGraph. */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowHitlCompletionService {

	private final WorkflowStateMachine stateMachine;

	public void completeWorkflowAfterHitl(String graphThreadId, OrchestratorResult result) {
		if (!StringUtils.hasText(graphThreadId) || !graphThreadId.startsWith("workflow-")) {
			return;
		}
		long workflowId;
		try {
			workflowId = Long.parseLong(graphThreadId.substring("workflow-".length()));
		} catch (NumberFormatException e) {
			return;
		}
		if (stateMachine.getExecution(workflowId) == null) {
			return;
		}
		try {
			if ("AWAITING_APPROVAL".equals(result.status())) {
				stateMachine.transition(workflowId, WorkflowState.PENDING_APPROVAL, "Human approval", null, null,
						"Revised after human rejection — awaiting approval again");
				stateMachine.savePipelineResult(workflowId, result.status(), result.report());
				return;
			}
			if ("COMPLETED".equals(result.status())) {
				stateMachine.transition(workflowId, WorkflowState.APPROVED, "Human approval", null, null,
						"Human approved report");
				stateMachine.transition(workflowId, WorkflowState.COMPLETED, "Human approval", null, null,
						"Report published after human review");
			} else if ("PARTIAL".equals(result.status()) || "NO_DATA".equals(result.status())) {
				stateMachine.transition(workflowId, WorkflowState.FAILED, "Human approval", null, null,
						"Pipeline ended with status: " + result.status());
			} else {
				stateMachine.transition(workflowId, WorkflowState.FAILED, "Human approval", null, null,
						"Unexpected outcome after HITL: " + result.status());
			}
			stateMachine.savePipelineResult(workflowId, result.status(), result.report());
		} catch (Exception e) {
			log.warn("Could not update workflow {} after HITL: {}", workflowId, e.getMessage());
		}
	}
}