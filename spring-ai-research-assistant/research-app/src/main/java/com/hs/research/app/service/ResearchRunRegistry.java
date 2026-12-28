package com.hs.research.app.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.hs.research.app.run.JdbcResearchRunStore;
import com.hs.research.common.dto.ResearchResponse;
import com.hs.research.common.dto.ResearchRunStatus;
import com.hs.research.common.progress.PipelineProgressCallback;
import com.hs.research.common.progress.RunEventPublisher;

@Service
public class ResearchRunRegistry implements PipelineProgressCallback {

	private final RunEventPublisher runEvents;
	private final JdbcResearchRunStore store;

	public ResearchRunRegistry(RunEventPublisher runEvents, JdbcResearchRunStore store) {
		this.runEvents = runEvents != null ? runEvents : RunEventPublisher.NOOP;
		this.store = store;
	}

	private static final java.util.Map<String, String> PHASE_LABELS = java.util.Map.ofEntries(
			java.util.Map.entry("GUARDRAILS", "Checking guardrails"),
			java.util.Map.entry("CACHE", "Checking semantic cache"),
			java.util.Map.entry("RESEARCHER", "Researcher · retrieving knowledge"),
			java.util.Map.entry("RAG_CORRECT", "Corrective RAG · re-retrieving knowledge"),
			java.util.Map.entry("WRITER", "Writer · drafting report"),
			java.util.Map.entry("REVIEWER", "Reviewer · scoring report"),
			java.util.Map.entry("REVISER", "Writer · revising report"),
			java.util.Map.entry("OUTPUT_CHECK", "Output moderation"),
			java.util.Map.entry("EVAL", "Scoring answer quality"),
			java.util.Map.entry("HUMAN_APPROVAL", "Awaiting human approval"),
			java.util.Map.entry("HITL_RESUME", "Human decision recorded — resuming pipeline"),
			java.util.Map.entry("DONE", "Complete"),
			java.util.Map.entry("STARTING", "Starting…"),
			java.util.Map.entry("FAILED", "Failed"));

	public String create() {
		return create(null);
	}

	public String create(Long workflowId) {
		String runId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
		String phase = "STARTING";
		store.insert(runId, workflowId, phase, label(phase));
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
	}

	public void completeAwaitingApproval(String runId, ResearchResponse result) {
		store.finish(runId, "HUMAN_APPROVAL", label("HUMAN_APPROVAL"), result, null);
		runEvents.publishTerminal(runId, "awaiting_approval", "AWAITING_APPROVAL");
	}

	public void fail(String runId, String error) {
		store.finish(runId, "FAILED", label("FAILED"), null, error);
		runEvents.publishTerminal(runId, "failed", error);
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
		return PHASE_LABELS.getOrDefault(phase, phase);
	}

	private static String label(String phase) {
		return phaseLabel(phase);
	}
}