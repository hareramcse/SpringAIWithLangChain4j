package com.hs.research.app.service;

import java.util.Map;

import org.springframework.stereotype.Component;

import com.hs.research.common.progress.PipelineProgressCallback;
import com.hs.research.workflow.workflow.WorkflowStateMachine;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Writes workflow audit rows using pipeline agent names (Researcher, Writer, …). */
@Slf4j
@Component
@RequiredArgsConstructor
public class WorkflowAgentAuditBridge implements PipelineProgressCallback {

	private static final Map<String, String> PHASE_AGENTS = Map.ofEntries(
			Map.entry("GUARDRAILS", "Guardrails"),
			Map.entry("CACHE", "Semantic cache"),
			Map.entry("RESEARCHER", "Researcher"),
			Map.entry("RAG_CORRECT", "Corrective RAG"),
			Map.entry("WRITER", "Writer"),
			Map.entry("REVIEWER", "Reviewer"),
			Map.entry("REVISER", "Writer"),
			Map.entry("OUTPUT_CHECK", "Content moderator"),
			Map.entry("EVAL", "Quality evaluator"),
			Map.entry("HUMAN_APPROVAL", "Human approval"));

	private static final Map<String, String> PHASE_NOTES = Map.ofEntries(
			Map.entry("GUARDRAILS", "Input moderation, injection check, PII redaction"),
			Map.entry("CACHE", "Lookup for semantically similar past question"),
			Map.entry("RESEARCHER", "Hybrid RAG retrieval and research brief"),
			Map.entry("RAG_CORRECT", "Reformulate query and hybrid RAG after review grounding gaps"),
			Map.entry("WRITER", "Draft structured report from brief"),
			Map.entry("REVIEWER", "Score report and verdict"),
			Map.entry("REVISER", "Revise report from reviewer feedback"),
			Map.entry("OUTPUT_CHECK", "Output moderation on final report"),
			Map.entry("EVAL", "Dokimos RAG quality scoring"),
			Map.entry("HUMAN_APPROVAL", "Paused for operator review (low reviewer score)"));

	private final WorkflowRunContext runContext;
	private final WorkflowStateMachine stateMachine;

	@Override
	public void onPhase(String runId, String phase) {
		if (phase == null || phase.isBlank() || "DONE".equals(phase) || "STARTING".equals(phase)) {
			return;
		}
		runContext.workflowIdForRun(runId).ifPresent(workflowId -> {
			String agent = PHASE_AGENTS.getOrDefault(phase, phase);
			String notes = PHASE_NOTES.getOrDefault(phase, "Pipeline phase: " + phase);
			try {
				stateMachine.recordAgentActivity(workflowId, agent, notes);
			} catch (Exception e) {
				log.warn("Could not record workflow audit for {} / {}: {}", workflowId, agent, e.getMessage());
			}
		});
	}
}