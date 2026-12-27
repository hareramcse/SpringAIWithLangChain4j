package com.hs.research.app.service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

@Component
public class WorkflowRunContext {

	private final ConcurrentHashMap<String, Long> workflowIdByRunId = new ConcurrentHashMap<>();

	public void bind(String runId, long workflowId) {
		if (runId != null && !runId.isBlank()) {
			workflowIdByRunId.put(runId, workflowId);
		}
	}

	public void unbind(String runId) {
		if (runId != null) {
			workflowIdByRunId.remove(runId);
		}
	}

	public Optional<Long> workflowIdForRun(String runId) {
		if (runId == null || runId.isBlank()) {
			return Optional.empty();
		}
		return Optional.ofNullable(workflowIdByRunId.get(runId));
	}

	public Map<String, Long> activeBindings() {
		return Map.copyOf(workflowIdByRunId);
	}
}