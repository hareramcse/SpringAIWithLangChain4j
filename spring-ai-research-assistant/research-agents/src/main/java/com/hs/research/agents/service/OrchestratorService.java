package com.hs.research.agents.service;

public interface OrchestratorService {

	OrchestratorResult execute(String question);

	default OrchestratorResult execute(String question, String runId) {
		return execute(question, runId, null, false);
	}

	/**
	 * @param graphThreadId when set, checkpoints are stored under this thread (e.g. workflow id)
	 * @param resumeGraph when true and a pending checkpoint exists, continue from the last node
	 */
	OrchestratorResult execute(String question, String runId, String graphThreadId, boolean resumeGraph);

	/** Resume graph after {@code POST /api/approvals/{id}/decide}; returns final pipeline result. */
	OrchestratorResult resumeHumanApproval(String pipelineId, boolean approved, String feedback);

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