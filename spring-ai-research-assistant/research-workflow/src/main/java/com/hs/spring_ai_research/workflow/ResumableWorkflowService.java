package com.hs.spring_ai_research.workflow;

import org.springframework.stereotype.Service;

import com.hs.spring_ai_research.agent.OrchestratorService;
import com.hs.spring_ai_research.agent.OrchestratorService.OrchestratorResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Persists workflow metadata and audit trail while running the LangGraph4j-backed research pipeline.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResumableWorkflowService {

	private final WorkflowStateMachine stateMachine;
	private final WorkflowAuditRepository auditRepo;
	private final OrchestratorService orchestratorService;

	/**
	 * Start a new research workflow with full state tracking.
	 */
	public WorkflowResult start(String question) {
		WorkflowExecution execution = stateMachine.createWorkflow(question);
		Long wfId = execution.getId();

		try {
			long pipelineStart = System.currentTimeMillis();
			stateMachine.transition(wfId, WorkflowState.RESEARCHING, "system", null, null,
					"LangGraph4j pipeline started");

			OrchestratorResult result = orchestratorService.execute(question);
			long duration = System.currentTimeMillis() - pipelineStart;

			stateMachine.transition(wfId, WorkflowState.WRITING, "langgraph4j", null, null,
					"Research phase complete");
			stateMachine.transition(wfId, WorkflowState.REVIEWING, "langgraph4j", null, null,
					"Report phase complete");

			WorkflowState terminal = mapTerminalState(result.status());
			stateMachine.transition(wfId, terminal, "langgraph4j", duration, null,
					"Pipeline finished: " + result.status());

			if (result.researchBrief() != null) {
				stateMachine.saveCheckpoint(wfId, result.researchBrief());
			}
			if (result.report() != null) {
				stateMachine.saveCheckpoint(wfId, result.report());
			}

			String details = result.review() != null ? result.review() : result.approvalPipelineId();
			return new WorkflowResult(wfId, result.status(), result.report(), details);

		} catch (Exception e) {
			log.error("Workflow {} failed: {}", wfId, e.getMessage());
			try {
				stateMachine.transition(wfId, WorkflowState.FAILED, "system", null, null, e.getMessage());
			} catch (Exception ex) {
				log.error("Failed to transition workflow {} to FAILED state", wfId);
			}
			return new WorkflowResult(wfId, "FAILED", null, e.getMessage());
		}
	}

	private WorkflowState mapTerminalState(String status) {
		return switch (status) {
			case "AWAITING_APPROVAL" -> WorkflowState.PENDING_APPROVAL;
			case "FAILED" -> WorkflowState.FAILED;
			default -> WorkflowState.COMPLETED;
		};
	}

	/**
	 * Resume a failed or paused workflow from its last checkpoint.
	 */
	public WorkflowResult resume(Long workflowId) {
		WorkflowExecution execution = stateMachine.getExecution(workflowId);
		if (execution == null) {
			return new WorkflowResult(workflowId, "NOT_FOUND", null, "Workflow not found");
		}

		if (!execution.getCurrentState().isResumable()) {
			return new WorkflowResult(workflowId, execution.getCurrentState().name(),
					null, "Workflow is not in a resumable state: " + execution.getCurrentState());
		}

		log.info("Resuming workflow {} from state {}", workflowId, execution.getCurrentState());
		return start(execution.getQuestion());
	}

	public WorkflowExecution getStatus(Long workflowId) {
		return stateMachine.getExecution(workflowId);
	}

	public java.util.List<WorkflowAuditEntry> getAuditTrail(Long workflowId) {
		return auditRepo.findByWorkflowIdOrderByTimestampAsc(workflowId);
	}

	public record WorkflowResult(Long workflowId, String status, String report, String details) {}
}