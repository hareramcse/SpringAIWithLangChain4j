package com.hs.research.common.dto;

/**
 * Output from the research pipeline (async runs, with-document, workflow).
 *
 * @param status             COMPLETED, PARTIAL, CACHED, BLOCKED, MODERATED, AWAITING_APPROVAL, or NO_DATA
 * @param report             the final report (null if blocked/no data)
 * @param review             the Reviewer's JSON assessment
 * @param researchBrief      raw research findings from the Researcher agent
 * @param error              non-null only when status is BLOCKED or MODERATED
 * @param metadata           pipeline execution metrics (includes upload filename/chunk count when used)
 * @param approvalPipelineId non-null only when status is AWAITING_APPROVAL
 */
public record ResearchResponse(
		String status,
		String report,
		String review,
		String researchBrief,
		String error,
		Metadata metadata,
		String approvalPipelineId,
		EvalScores evalScores
) {
	/** Dokimos RAG quality for this answer (null when skipped or not applicable). */
	public record EvalScores(
			int faithfulness,
			int relevance,
			int hallucinationFree,
			double overallScore,
			String verdict) {}

	public record Metadata(
			/** CACHE_HIT or FULL_PIPELINE */
			String responseSource,
			String cacheStatus,
			String modelUsed,
			int agentCalls,
			long durationMs,
			long inputTokens,
			long outputTokens,
			double runCostUsd,
			String uploadedFilename,
			Integer chunksIngested
	) {
		public Metadata(
				String responseSource,
				String cacheStatus,
				String modelUsed,
				int agentCalls,
				long durationMs,
				long inputTokens,
				long outputTokens,
				double runCostUsd) {
			this(responseSource, cacheStatus, modelUsed, agentCalls, durationMs,
					inputTokens, outputTokens, runCostUsd, null, null);
		}

		public static Metadata withUpload(
				String responseSource,
				String cacheStatus,
				String modelUsed,
				int agentCalls,
				long durationMs,
				long inputTokens,
				long outputTokens,
				double runCostUsd,
				String uploadedFilename,
				int chunksIngested) {
			return new Metadata(responseSource, cacheStatus, modelUsed, agentCalls, durationMs,
					inputTokens, outputTokens, runCostUsd, uploadedFilename, chunksIngested);
		}
	}
}