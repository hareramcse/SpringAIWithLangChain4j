package com.hs.research.app.observability;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

@Component
public class ResearchPipelineMetrics {

	private final Counter runsStarted;
	private final Counter runsCompleted;
	private final Counter runsFailed;
	private final Counter runsAwaitingApproval;
	private final Counter ragRetrieves;
	private final Counter documentsIngested;
	private final Counter hitlDecisions;
	private final AtomicLong lastRagSegmentCount = new AtomicLong(0);
	private final Timer ragRetrieveTimer;

	public ResearchPipelineMetrics(MeterRegistry registry) {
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

	public void recordRunCreated() {
		runsStarted.increment();
	}

	public void recordRunOutcome(String terminalPhase) {
		if ("FAILED".equals(terminalPhase)) {
			runsFailed.increment();
		} else if ("HUMAN_APPROVAL".equals(terminalPhase)) {
			runsAwaitingApproval.increment();
		} else {
			runsCompleted.increment();
		}
	}

	public void recordRagRetrieve(int segmentCount, long durationNanos) {
		ragRetrieves.increment();
		ragRetrieveTimer.record(durationNanos, TimeUnit.NANOSECONDS);
		lastRagSegmentCount.set(segmentCount);
	}

	public void recordIngest(int chunks) {
		if (chunks > 0) {
			documentsIngested.increment(chunks);
		}
	}

	public void recordHitlDecision() {
		hitlDecisions.increment();
	}
}