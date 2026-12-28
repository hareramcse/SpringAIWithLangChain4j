package com.hs.research.common.progress;

import java.util.Map;

/** Shared run-phase labels for registry, SSE, and UI polling. */
public final class PipelinePhases {

	private static final Map<String, String> LABELS = Map.ofEntries(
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

	private PipelinePhases() {}

	public static String label(String phase) {
		if (phase == null || phase.isBlank()) {
			return phase;
		}
		return LABELS.getOrDefault(phase, phase);
	}
}