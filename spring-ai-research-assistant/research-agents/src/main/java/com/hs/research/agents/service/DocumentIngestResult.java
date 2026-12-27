package com.hs.research.agents.service;

public record DocumentIngestResult(
		int chunksCreated,
		boolean duplicate,
		String source,
		int chunksInKnowledgeBase) {

	public static DocumentIngestResult created(int chunks, String source) {
		return new DocumentIngestResult(chunks, false, source, chunks);
	}

	public static DocumentIngestResult duplicate(String requestedSource, String existingSource, int existingChunks) {
		return new DocumentIngestResult(0, true, existingSource, existingChunks);
	}
}