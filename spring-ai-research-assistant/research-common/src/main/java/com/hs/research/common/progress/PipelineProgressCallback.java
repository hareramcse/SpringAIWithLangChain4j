package com.hs.research.common.progress;

/** Optional hook for UI polling — graph nodes report the active agent phase per run id. */
@FunctionalInterface
public interface PipelineProgressCallback {

	void onPhase(String runId, String phase);

	PipelineProgressCallback NOOP = (runId, phase) -> {};
}