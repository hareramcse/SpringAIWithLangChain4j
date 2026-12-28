package com.hs.research.app.observability;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.stereotype.Component;

import com.hs.research.common.observability.CostTracker;
import com.hs.research.common.observability.ResearchObservability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.binder.MeterBinder;

@Component
public class ResearchPipelineMetrics implements ResearchObservability, MeterBinder {

	private final CostTracker costTracker;
	private final Counter runsStarted;
	private final Counter runsCompleted;
	private final Counter runsFailed;
	private final Counter runsAwaitingApproval;
	private final Counter ragRetrieves;
	private final Counter documentsIngested;
	private final Counter hitlDecisions;
	private final AtomicLong lastRagSegmentCount = new AtomicLong(0);
	private final Timer ragRetrieveTimer;

	public ResearchPipelineMetrics(MeterRegistry registry, CostTracker costTracker) {
		this.costTracker = costTracker;
		this.runsStarted = registry.counter("research.runs.started");
		this.runsCompleted = registry.counter("research.runs.completed");
		this.runsFailed = registry.counter("research.runs.failed");
		this.runsAwaitingApproval = registry.counter("research.runs.awaiting_approval");
		this.ragRetrieves = registry.counter("research.rag.retrieves");
		this.documentsIngested = registry.counter("research.documents.ingested");
		this.hitlDecisions = registry.counter("research.hitl.decisions");
		this.ragRetrieveTimer = registry.timer("research.rag.retrieve.duration");
		registry.gauge("research.rag.last_segment_count", lastRagSegmentCount);
	}

	@Override
	public void bindTo(MeterRegistry registry) {
		Gauge.builder("research.llm.tokens.input.total", costTracker, c -> c.snapshot().inputTokens())
				.register(registry);
		Gauge.builder("research.llm.tokens.output.total", costTracker, c -> c.snapshot().outputTokens())
				.register(registry);
		Gauge.builder("research.llm.calls.total", costTracker, c -> c.snapshot().callCount())
				.register(registry);
		Gauge.builder("research.llm.cost.usd.total", costTracker, c -> c.snapshot().totalCostUsd())
				.register(registry);
	}

	@Override
	public void onRunCreated() {
		runsStarted.increment();
	}

	@Override
	public void onRunFinished(String terminalPhase) {
		if ("FAILED".equals(terminalPhase)) {
			runsFailed.increment();
		} else if ("HUMAN_APPROVAL".equals(terminalPhase)) {
			runsAwaitingApproval.increment();
		} else {
			runsCompleted.increment();
		}
	}

	@Override
	public void onRagRetrieveFinished(int segmentCount, long durationNanos) {
		ragRetrieves.increment();
		ragRetrieveTimer.record(durationNanos, TimeUnit.NANOSECONDS);
		lastRagSegmentCount.set(segmentCount);
	}

	@Override
	public void onIngestedChunks(int chunkCount) {
		if (chunkCount > 0) {
			documentsIngested.increment(chunkCount);
		}
	}

	@Override
	public void onHitlDecision() {
		hitlDecisions.increment();
	}
}