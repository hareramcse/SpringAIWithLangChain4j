package com.hs.research.workflow.service.impl;

import org.springframework.stereotype.Service;

import com.hs.research.agents.graph.GraphThreadIds;
import com.hs.research.agents.service.OrchestratorService;
import com.hs.research.agents.service.OrchestratorService.OrchestratorResult;
import com.hs.research.workflow.service.ResumableWorkflowService;
import com.hs.research.workflow.workflow.WorkflowAuditEntry;
import com.hs.research.workflow.workflow.WorkflowAuditRepository;
import com.hs.research.workflow.workflow.WorkflowExecution;
import com.hs.research.workflow.workflow.WorkflowState;
import com.hs.research.workflow.workflow.WorkflowStateMachine;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResumableWorkflowServiceImpl implements ResumableWorkflowService {

	private final WorkflowStateMachine stateMachine;
	private final WorkflowAuditRepository auditRepo;
	private final OrchestratorService orchestratorService;

	@Override
	public WorkflowResult start(String question) {
		WorkflowExecution execution = stateMachine.createWorkflow(question);
		Long wfId = execution.getId();

		try {
			long pipelineStart = System.currentTimeMillis();
			stateMachine.transition(wfId, WorkflowState.RESEARCHING, "Workflow coordinator", null, null,
					"Research pipeline started");

			OrchestratorResult result = orchestratorService.execute(
					question, null, GraphThreadIds.workflow(wfId), false);
			long duration = System.currentTimeMillis() - pipelineStart;

			stateMachine.transition(wfId, WorkflowState.WRITING, "Researcher", null, null,
					"Research brief complete");
			stateMachine.transition(wfId, WorkflowState.REVIEWING, "Writer", null, null,
					"Report draft complete");

			WorkflowState terminal = mapTerminalState(result.status());
			String terminalAgent = terminal == WorkflowState.PENDING_APPROVAL ? "Human approval" : "Reviewer";
			stateMachine.transition(wfId, terminal, terminalAgent, duration, null,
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
				stateMachine.transition(wfId, WorkflowState.FAILED, "Workflow coordinator", null, null, e.getMessage());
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

	@Override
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

	@Override
	public WorkflowExecution getStatus(Long workflowId) {
		return stateMachine.getExecution(workflowId);
	}

	@Override
	public java.util.List<WorkflowAuditEntry> getAuditTrail(Long workflowId) {
		return auditRepo.findByWorkflowIdOrderByTimestampAsc(workflowId);
	}
}