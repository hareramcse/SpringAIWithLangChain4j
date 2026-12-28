package com.hs.research.app.observability;

import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

import com.hs.research.common.observability.ResearchObservability;

@Component
public class ResearchObservabilityBridge implements ResearchObservability {

	private final ResearchPipelineMetrics metrics;

	public ResearchObservabilityBridge(ResearchPipelineMetrics metrics) {
		this.metrics = metrics;
	}

	@Override
	public void onRunCreated() {
		metrics.recordRunCreated();
	}

	@Override
	public void onRunFinished(String terminalPhase) {
		metrics.recordRunOutcome(terminalPhase);
	}

	@Override
	public void onRagRetrieveFinished(int segmentCount, long durationNanos) {
		metrics.recordRagRetrieve(segmentCount, durationNanos);
	}

	@Override
	public void onIngestedChunks(int chunkCount) {
		metrics.recordIngest(chunkCount);
	}

	@Override
	public void onHitlDecision() {
		metrics.recordHitlDecision();
	}
}