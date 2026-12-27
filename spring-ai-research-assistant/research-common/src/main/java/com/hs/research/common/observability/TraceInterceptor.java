package com.hs.research.common.observability;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/** In-memory LLM call traces for the operator console (fed by {@link CostTrackingChatModelListener}). */
@Slf4j
@Service
public class TraceInterceptor {

	private final CopyOnWriteArrayList<TraceRecord> traces = new CopyOnWriteArrayList<>();
	private final CostTracker costTracker;

	public TraceInterceptor(CostTracker costTracker) {
		this.costTracker = costTracker;
	}

	public TraceRecord recordObservedCall(
			String operation,
			String model,
			int inputTokens,
			int outputTokens,
			long latencyMs,
			String prompt,
			String response,
			boolean success,
			String error) {
		int in = Math.max(0, inputTokens);
		int out = Math.max(0, outputTokens);
		if (success) {
			costTracker.recordUsage(model, operation, in, out);
		}

		TraceRecord record = new TraceRecord(
				operation, model, truncate(prompt, 200), truncate(response, 200),
				in, out, latencyMs, success, error, System.currentTimeMillis());
		traces.add(record);

		if (success) {
			log.info("[TRACE] op={} model={} latency={}ms tokens={}+{} status=OK",
					operation, model, latencyMs, in, out);
		}
		return record;
	}

	public List<TraceRecord> getRecentTraces(int limit) {
		int size = traces.size();
		int from = Math.max(0, size - limit);
		return traces.subList(from, size);
	}

	private static String truncate(String text, int maxLength) {
		if (text == null) return null;
		return text.length() <= maxLength ? text : text.substring(0, maxLength) + "...";
	}

	public record TraceRecord(
			String operation,
			String model,
			String promptPreview,
			String responsePreview,
			int inputTokens,
			int outputTokens,
			long latencyMs,
			boolean success,
			String error,
			long timestamp
	) {}
}