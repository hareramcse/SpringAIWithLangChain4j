package com.hs.research.common.observability;

/**
 * Hook points for pipeline / RAG / ingest metrics (implemented in research-app).
 */
public interface ResearchObservability {

	ResearchObservability NOOP = new ResearchObservability() {};

	default void onRunCreated() {}

	default void onRunFinished(String terminalPhase) {}

	default void onRagRetrieveFinished(int segmentCount, long durationNanos) {}

	default void onIngestedChunks(int chunkCount) {}

	default void onHitlDecision() {}
}