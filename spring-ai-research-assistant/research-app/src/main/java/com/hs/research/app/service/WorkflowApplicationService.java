package com.hs.research.app.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hs.research.agents.graph.GraphThreadIds;
import com.hs.research.common.dto.ResearchResponse;
import com.hs.research.common.dto.ResearchRunOptions;
import com.hs.research.common.dto.WorkflowRunAccepted;
import com.hs.research.common.exception.WorkflowNotResumableException;
import com.hs.research.workflow.workflow.WorkflowAuditEntry;
import com.hs.research.workflow.workflow.WorkflowAuditRepository;
import com.hs.research.workflow.workflow.WorkflowExecution;
import com.hs.research.workflow.workflow.WorkflowState;
import com.hs.research.workflow.workflow.WorkflowStateMachine;

import lombok.extern.slf4j.Slf4j;

/**
 * Durable workflow runs: JPA audit + same guardrails/cache/pipeline as {@code /api/research}.
 */
@Slf4j
@Service
public class WorkflowApplicationService {

	private static final ObjectMapper JSON = new ObjectMapper();

	private final WorkflowStateMachine stateMachine;
	private final ResearchExecutionService researchExecutionService;
	private final ResearchRunRegistry runRegistry;
	private final Executor researchRunExecutor;
	private final WorkflowAuditRepository auditRepository;

	private final ConcurrentHashMap<Long, String> activeRunByWorkflow = new ConcurrentHashMap<>();
	private final WorkflowRunContext workflowRunContext;
	private final AtomicBoolean applicationShuttingDown = new AtomicBoolean(false);

	public WorkflowApplicationService(
			WorkflowStateMachine stateMachine,
			ResearchExecutionService researchExecutionService,
			ResearchRunRegistry runRegistry,
			WorkflowRunContext workflowRunContext,
			@Qualifier("researchRunExecutor") Executor researchRunExecutor,
			WorkflowAuditRepository auditRepository) {
		this.stateMachine = stateMachine;
		this.researchExecutionService = researchExecutionService;
		this.runRegistry = runRegistry;
		this.workflowRunContext = workflowRunContext;
		this.researchRunExecutor = researchRunExecutor;
		this.auditRepository = auditRepository;
	}

	@EventListener(ContextClosedEvent.class)
	public void onContextClosed() {
		applicationShuttingDown.set(true);
		log.warn("Application shutting down — in-flight workflow runs will not be marked COMPLETED");
	}

	public WorkflowRunAccepted startAsync(String question, boolean skipCache) {
		WorkflowExecution created = stateMachine.createWorkflow(question);
		long workflowId = created.getId();
		String runId = runRegistry.create();
		activeRunByWorkflow.put(workflowId, runId);
		workflowRunContext.bind(runId, workflowId);

		researchRunExecutor.execute(() -> {
			try {
				executePipeline(workflowId, question, skipCache, runId, false);
			} finally {
				activeRunByWorkflow.remove(workflowId);
				workflowRunContext.unbind(runId);
			}
		});
		return new WorkflowRunAccepted(workflowId, runId);
	}

	public String activeRunId(long workflowId) {
		return activeRunByWorkflow.get(workflowId);
	}

	public WorkflowExecution getWorkflow(long workflowId) {
		return stateMachine.getExecution(workflowId);
	}

	public java.util.List<WorkflowAuditEntry> getAudit(long workflowId) {
		return auditRepository.findByWorkflowIdOrderByTimestampAsc(workflowId);
	}

	public WorkflowRunAccepted resumeAsync(long workflowId) {
		WorkflowExecution execution = stateMachine.getExecution(workflowId);
		if (execution == null) {
			throw new IllegalArgumentException("Workflow not found: " + workflowId);
		}
		if (!execution.getCurrentState().isResumable()) {
			throw new WorkflowNotResumableException(workflowId, execution.getCurrentState().name());
		}
		String runId = runRegistry.create();
		activeRunByWorkflow.put(workflowId, runId);
		workflowRunContext.bind(runId, workflowId);
		String question = execution.getQuestion();
		researchRunExecutor.execute(() -> {
			try {
				executePipeline(workflowId, question, true, runId, true);
			} finally {
				activeRunByWorkflow.remove(workflowId);
				workflowRunContext.unbind(runId);
			}
		});
		return new WorkflowRunAccepted(workflowId, runId);
	}

	private void executePipeline(
			long workflowId, String question, boolean skipCache, String runId, boolean resumeGraph) {
		try {
			if (!resumeGraph) {
				stateMachine.transition(workflowId, WorkflowState.RESEARCHING, "Workflow coordinator", null, null,
						"Research pipeline started");
			} else {
				stateMachine.recordAgentActivity(workflowId, "Workflow coordinator",
						"Resuming LangGraph pipeline from last checkpoint");
			}

			long start = System.currentTimeMillis();
			String graphThread = GraphThreadIds.workflow(workflowId);
			ResearchResponse response = researchExecutionService.execute(
					ResearchRunOptions.withGraph(question, skipCache, runId, graphThread, resumeGraph));
			long duration = System.currentTimeMillis() - start;

			if (applicationShuttingDown.get()) {
				abortForShutdown(workflowId, runId);
				return;
			}

			stateMachine.transition(workflowId, WorkflowState.WRITING, "Researcher", null, null,
					"Research brief complete");
			stateMachine.transition(workflowId, WorkflowState.REVIEWING, "Writer", duration, null,
					"Report draft complete");
			WorkflowState terminal = mapTerminal(response.status());
			String terminalAgent = terminal == WorkflowState.PENDING_APPROVAL ? "Human approval" : "Reviewer";
			stateMachine.transition(workflowId, terminal, terminalAgent, duration, null,
					"Pipeline finished: " + response.status());
			stateMachine.savePipelineResult(workflowId, response.status(), writeCheckpoint(response));

			if ("AWAITING_APPROVAL".equals(response.status())) {
				runRegistry.completeAwaitingApproval(runId, response);
			} else {
				runRegistry.complete(runId, response);
			}
		} catch (Exception e) {
			if (applicationShuttingDown.get()) {
				abortForShutdown(workflowId, runId);
				return;
			}
			log.error("Workflow {} failed: {}", workflowId, e.getMessage(), e);
			try {
				stateMachine.transition(workflowId, WorkflowState.FAILED, "Workflow coordinator", null, null,
						e.getMessage());
			} catch (Exception ex) {
				log.warn("Could not mark workflow {} FAILED: {}", workflowId, ex.getMessage());
			}
			runRegistry.fail(runId, e.getMessage() != null ? e.getMessage() : "Workflow failed");
		}
	}

	private void abortForShutdown(long workflowId, String runId) {
		log.warn("Workflow {} interrupted by application shutdown (run {})", workflowId, runId);
		try {
			stateMachine.transition(workflowId, WorkflowState.FAILED, "Workflow coordinator", null, null,
					"Application stopped while pipeline was running — use Resume to continue from checkpoint");
		} catch (Exception ex) {
			log.warn("Could not mark workflow {} FAILED on shutdown: {}", workflowId, ex.getMessage());
		}
		runRegistry.fail(runId, "Application stopped while pipeline was running");
	}

	private static WorkflowState mapTerminal(String status) {
		if (status == null) {
			return WorkflowState.FAILED;
		}
		return switch (status) {
			case "AWAITING_APPROVAL" -> WorkflowState.PENDING_APPROVAL;
			case "BLOCKED", "MODERATED", "FAILED" -> WorkflowState.FAILED;
			default -> WorkflowState.COMPLETED;
		};
	}

	private static String writeCheckpoint(ResearchResponse response) {
		try {
			return JSON.writeValueAsString(Map.of(
					"status", response.status(),
					"report", nullToEmpty(response.report()),
					"researchBrief", nullToEmpty(response.researchBrief()),
					"review", nullToEmpty(response.review())));
		} catch (JsonProcessingException e) {
			return response.report();
		}
	}

	private static String nullToEmpty(String s) {
		return s != null ? s : "";
	}
}