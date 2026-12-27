package com.hs.research.eval.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public interface DebugService {

	boolean isEnabled();

	void setEnabled(boolean enabled);

	DebugTrace startTrace(String requestId);

	void addStep(String requestId, String stepName, String input, String output, long durationMs);

	DebugTrace completeTrace(String requestId, String finalOutput);

	DebugTrace getTrace(String requestId);

	Map<String, String> listTraces();

	class DebugTrace {
		public final String requestId;
		public final Instant startedAt;
		public final List<DebugStep> steps = new java.util.ArrayList<>();
		public Instant completedAt;
		public String finalOutput;
		public long totalDurationMs;

		public DebugTrace(String requestId, Instant startedAt) {
			this.requestId = requestId;
			this.startedAt = startedAt;
		}
	}

	record DebugStep(String stepName, String input, String output, long durationMs, Instant timestamp) {}
}