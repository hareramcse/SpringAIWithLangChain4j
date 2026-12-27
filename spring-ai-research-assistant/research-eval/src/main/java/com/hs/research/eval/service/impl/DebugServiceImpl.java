package com.hs.research.eval.service.impl;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.stereotype.Service;

import com.hs.research.eval.service.DebugService;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class DebugServiceImpl implements DebugService {

	private final AtomicBoolean debugEnabled = new AtomicBoolean(false);
	private final ConcurrentHashMap<String, DebugTrace> traces = new ConcurrentHashMap<>();

	@Override
	public boolean isEnabled() {
		return debugEnabled.get();
	}

	@Override
	public void setEnabled(boolean enabled) {
		debugEnabled.set(enabled);
		log.info("Debug mode {}", enabled ? "ENABLED" : "DISABLED");
	}

	@Override
	public DebugTrace startTrace(String requestId) {
		if (!debugEnabled.get()) return null;

		DebugTrace trace = new DebugTrace(requestId, Instant.now());
		traces.put(requestId, trace);
		return trace;
	}

	@Override
	public void addStep(String requestId, String stepName, String input, String output, long durationMs) {
		DebugTrace trace = traces.get(requestId);
		if (trace == null) return;

		trace.steps.add(new DebugStep(stepName, input, output, durationMs, Instant.now()));
		log.debug("Debug step: {} -> {} ({}ms)", requestId, stepName, durationMs);
	}

	@Override
	public DebugTrace completeTrace(String requestId, String finalOutput) {
		DebugTrace trace = traces.get(requestId);
		if (trace == null) return null;

		trace.completedAt = Instant.now();
		trace.finalOutput = finalOutput;
		trace.totalDurationMs = java.time.Duration.between(trace.startedAt, trace.completedAt).toMillis();

		if (traces.size() > 100) {
			String oldest = traces.keySet().iterator().next();
			traces.remove(oldest);
		}

		return trace;
	}

	@Override
	public DebugTrace getTrace(String requestId) {
		return traces.get(requestId);
	}

	@Override
	public Map<String, String> listTraces() {
		Map<String, String> summary = new ConcurrentHashMap<>();
		traces.forEach((k, v) -> summary.put(k, v.steps.size() + " steps, " +
				(v.completedAt != null ? "completed" : "in-progress")));
		return summary;
	}
}