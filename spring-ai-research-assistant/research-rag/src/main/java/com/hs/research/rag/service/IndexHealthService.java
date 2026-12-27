package com.hs.research.rag.service;

public interface IndexHealthService {

	IndexHealth getIndexHealth(String configuredEmbeddingModel);

	record IndexHealth(
			long chunkCount,
			String configuredEmbeddingModel,
			String status,
			String message) {}
}