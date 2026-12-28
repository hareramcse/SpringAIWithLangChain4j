package com.hs.research.common.dto;

/** Parameters for the research execution pipeline (guardrails → orchestrator → eval). */
public record ResearchRunOptions(
		String question,
		boolean skipCache,
		String uploadedFilename,
		Integer chunksIngested,
		String runId,
		String graphThreadId,
		boolean resumeGraph) {

	public static ResearchRunOptions of(String question, boolean skipCache) {
		return new ResearchRunOptions(question, skipCache, null, null, null, null, false);
	}

	public static ResearchRunOptions withRun(String question, boolean skipCache, String runId) {
		return new ResearchRunOptions(question, skipCache, null, null, runId, null, false);
	}

	public static ResearchRunOptions withGraph(
			String question,
			boolean skipCache,
			String runId,
			String graphThreadId,
			boolean resumeGraph) {
		return new ResearchRunOptions(question, skipCache, null, null, runId, graphThreadId, resumeGraph);
	}

	public static ResearchRunOptions withUpload(
			String question,
			boolean skipCache,
			String uploadedFilename,
			int chunksIngested) {
		return new ResearchRunOptions(question, skipCache, uploadedFilename, chunksIngested, null, null, false);
	}
}