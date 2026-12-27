package com.hs.research.app.service;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.hs.research.common.dto.ResearchResponse;
import com.hs.research.common.dto.ResearchRunStatus;
import com.hs.research.common.progress.PipelineProgressCallback;
import com.hs.research.common.progress.RunEventPublisher;

@Service
public class ResearchRunRegistry implements PipelineProgressCallback {

	private final RunEventPublisher runEvents;

	public ResearchRunRegistry(RunEventPublisher runEvents) {
		this.runEvents = runEvents != null ? runEvents : RunEventPublisher.NOOP;
	}

	private static final Map<String, String> PHASE_LABELS = Map.ofEntries(
			Map.entry("GUARDRAILS", "Checking guardrails"),
			Map.entry("CACHE", "Checking semantic cache"),
			Map.entry("RESEARCHER", "Researcher · retrieving knowledge"),
			Map.entry("RAG_CORRECT", "Corrective RAG · re-retrieving knowledge"),
			Map.entry("WRITER", "Writer · drafting report"),
			Map.entry("REVIEWER", "Reviewer · scoring report"),
			Map.entry("REVISER", "Writer · revising report"),
			Map.entry("OUTPUT_CHECK", "Output moderation"),
			Map.entry("EVAL", "Scoring answer quality"),
			Map.entry("HUMAN_APPROVAL", "Awaiting human approval"),
			Map.entry("HITL_RESUME", "Human decision recorded — resuming pipeline"),
			Map.entry("DONE", "Complete"),
			Map.entry("STARTING", "Starting…"),
			Map.entry("FAILED", "Failed"));

	private final ConcurrentHashMap<String, RunRecord> runs = new ConcurrentHashMap<>();

	public String create() {
		String runId = UUID.randomUUID().toString().substring(0, 8);
		runs.put(runId, new RunRecord(runId, "STARTING", label("STARTING"), false, null, null, Instant.now()));
		return runId;
	}

	@Override
	public void onPhase(String runId, String phase) {
		if (runId == null || runId.isBlank()) {
			return;
		}
		runs.computeIfPresent(runId, (id, rec) -> rec.withPhase(phase));
	}

	public void complete(String runId, ResearchResponse result) {
		runs.computeIfPresent(runId, (id, rec) -> rec.finished("DONE", true, result, null));
		runEvents.publishTerminal(runId, "complete", result != null ? result.status() : "COMPLETED");
	}

	/** Run finished but blocked on {@code GET /api/approvals} + decide. */
	public void completeAwaitingApproval(String runId, ResearchResponse result) {
		runs.computeIfPresent(runId, (id, rec) -> rec.finished("HUMAN_APPROVAL", true, result, null));
		runEvents.publishTerminal(runId, "awaiting_approval", "AWAITING_APPROVAL");
	}

	public void fail(String runId, String error) {
		runs.computeIfPresent(runId, (id, rec) -> rec.finished("FAILED", true, null, error));
		runEvents.publishTerminal(runId, "failed", error);
	}

	/** Marks a finished run active again (e.g. graph resumes after HITL decide). */
	public void markInProgress(String runId, String phase) {
		if (runId == null || runId.isBlank() || phase == null || phase.isBlank()) {
			return;
		}
		runs.computeIfPresent(runId, (id, rec) -> rec.withPhase(phase));
		runEvents.publishPhase(runId, phase, label(phase));
	}

	public Optional<ResearchRunStatus> get(String runId) {
		RunRecord rec = runs.get(runId);
		if (rec == null) {
			return Optional.empty();
		}
		return Optional.of(new ResearchRunStatus(
				rec.runId(), rec.phase(), rec.phaseLabel(), rec.complete(), rec.result(), rec.error()));
	}

	public static String phaseLabel(String phase) {
		return PHASE_LABELS.getOrDefault(phase, phase);
	}

	private static String label(String phase) {
		return phaseLabel(phase);
	}

	private record RunRecord(
			String runId,
			String phase,
			String phaseLabel,
			boolean complete,
			ResearchResponse result,
			String error,
			Instant startedAt) {

		RunRecord withPhase(String newPhase) {
			return new RunRecord(runId, newPhase, label(newPhase), false, result, error, startedAt);
		}

		RunRecord finished(String newPhase, boolean done, ResearchResponse res, String err) {
			return new RunRecord(runId, newPhase, label(newPhase), done, res, err, startedAt);
		}
	}
}