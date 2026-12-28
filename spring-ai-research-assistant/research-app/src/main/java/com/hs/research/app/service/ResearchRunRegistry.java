package com.hs.research.app.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.hs.research.app.run.JdbcResearchRunStore;
import com.hs.research.common.dto.ResearchResponse;
import com.hs.research.common.dto.ResearchRunStatus;
import com.hs.research.common.observability.ResearchObservability;
import com.hs.research.common.progress.PipelinePhases;
import com.hs.research.common.progress.PipelineProgressCallback;
import com.hs.research.common.progress.RunEventPublisher;

@Service
public class ResearchRunRegistry implements PipelineProgressCallback {

	private final RunEventPublisher runEvents;
	private final JdbcResearchRunStore store;
	private final ResearchObservability observability;

	public ResearchRunRegistry(
			RunEventPublisher runEvents,
			JdbcResearchRunStore store,
			ResearchObservability observability) {
		this.runEvents = runEvents != null ? runEvents : RunEventPublisher.NOOP;
		this.store = store;
		this.observability = observability != null ? observability : ResearchObservability.NOOP;
	}

	public String create() {
		return create(null);
	}

	public String create(Long workflowId) {
		String runId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
		String phase = "STARTING";
		store.insert(runId, workflowId, phase, label(phase));
		observability.onRunCreated();
		return runId;
	}

	@Override
	public void onPhase(String runId, String phase) {
		if (runId == null || runId.isBlank()) {
			return;
		}
		store.updatePhase(runId, phase, label(phase), false);
	}

	public void complete(String runId, ResearchResponse result) {
		store.finish(runId, "DONE", label("DONE"), result, null);
		runEvents.publishTerminal(runId, "complete", result != null ? result.status() : "COMPLETED");
		observability.onRunFinished("DONE");
	}

	public void completeAwaitingApproval(String runId, ResearchResponse result) {
		store.finish(runId, "HUMAN_APPROVAL", label("HUMAN_APPROVAL"), result, null);
		runEvents.publishTerminal(runId, "awaiting_approval", "AWAITING_APPROVAL");
		observability.onRunFinished("HUMAN_APPROVAL");
	}

	public void fail(String runId, String error) {
		store.finish(runId, "FAILED", label("FAILED"), null, error);
		runEvents.publishTerminal(runId, "failed", error);
		observability.onRunFinished("FAILED");
	}

	public void markInProgress(String runId, String phase) {
		if (runId == null || runId.isBlank() || phase == null || phase.isBlank()) {
			return;
		}
		store.updatePhase(runId, phase, label(phase), false);
		runEvents.publishPhase(runId, phase, label(phase));
	}

	public Optional<ResearchRunStatus> get(String runId) {
		return store.find(runId);
	}

	public Optional<String> activeRunIdForWorkflow(long workflowId) {
		return store.findActiveRunIdForWorkflow(workflowId);
	}

	public static String phaseLabel(String phase) {
		return PipelinePhases.label(phase);
	}

	private static String label(String phase) {
		return PipelinePhases.label(phase);
	}
}