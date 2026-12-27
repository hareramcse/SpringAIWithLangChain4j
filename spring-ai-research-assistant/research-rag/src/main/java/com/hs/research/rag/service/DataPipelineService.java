package com.hs.research.rag.service;

public interface DataPipelineService {

	PipelineResult ingest(String text, String source, String category);

	PipelineStats getStats();

	record PipelineResult(boolean success, String status, int chunks, String message) {}

	record PipelineStats(
			long totalIngested, long totalDeduplicated, long totalRejected,
			int activeDocuments, int bm25IndexSize
	) {}
}