package com.hs.research.agents.service;

public interface OrchestratorService {

	OrchestratorResult execute(String question);

	record OrchestratorResult(
			String status,
			String report,
			String review,
			String researchBrief,
			PipelineMetadata metadata,
			String approvalPipelineId
	) {}

	record PipelineMetadata(
			int totalAgentCalls,
			int revisionCycles,
			String researcherConfidence,
			long durationMs
	) {}
}