package com.hs.research.app.service;

import com.hs.research.common.dto.ResearchResponse;

public interface ResearchExecutionService {

	ResearchResponse execute(
			String question,
			boolean skipCache,
			String uploadedFilename,
			Integer chunksIngested);

	ResearchResponse execute(
			String question,
			boolean skipCache,
			String uploadedFilename,
			Integer chunksIngested,
			String runId);
}