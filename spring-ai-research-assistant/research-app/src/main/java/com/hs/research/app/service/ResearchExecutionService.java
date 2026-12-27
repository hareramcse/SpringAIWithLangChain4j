package com.hs.research.app.service;

import com.hs.research.common.dto.ResearchResponse;

public interface ResearchExecutionService {

	ResearchResponse execute(
			String question,
			boolean skipCache,
			String uploadedFilename,
			Integer chunksIngested);

	default ResearchResponse execute(
			String question,
			boolean skipCache,
			String uploadedFilename,
			Integer chunksIngested,
			String runId) {
		return execute(question, skipCache, uploadedFilename, chunksIngested, runId, null, false);
	}

	/**
	 * @param graphThreadId LangGraph checkpoint thread (e.g. {@code workflow-42}); null for one-shot runs
	 * @param resumeGraph continue from PostgreSQL checkpoint when a pending node exists
	 */
	ResearchResponse execute(
			String question,
			boolean skipCache,
			String uploadedFilename,
			Integer chunksIngested,
			String runId,
			String graphThreadId,
			boolean resumeGraph);
}