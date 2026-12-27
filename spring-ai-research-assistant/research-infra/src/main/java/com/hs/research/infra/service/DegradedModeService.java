package com.hs.research.infra.service;

public interface DegradedModeService {

	enum DegradationLevel {
		FULL("All features active"),
		REDUCED("Skip revision cycles and advanced RAG"),
		MINIMAL("Cache-only + fast model, skip review"),
		OFFLINE("Static responses only, no LLM calls");

		public final String description;
		DegradationLevel(String description) { this.description = description; }
	}

	DegradationLevel getCurrentLevel();

	void reportSuccess();

	void reportFailure(String reason);

	void reportHighLatency(long latencyMs, long budgetMs);

	void setLevel(DegradationLevel level);

	boolean shouldSkipRevision();

	boolean shouldUseCacheOnly();

	boolean shouldUseStaticDefaults();
}