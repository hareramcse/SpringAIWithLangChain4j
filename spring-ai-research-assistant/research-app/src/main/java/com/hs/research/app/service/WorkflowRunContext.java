package com.hs.research.app.service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.hs.research.app.run.JdbcResearchRunStore;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class WorkflowRunContext {

	private final JdbcResearchRunStore runStore;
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
		Long bound = workflowIdByRunId.get(runId);
		if (bound != null) {
			return Optional.of(bound);
		}
		return runStore.findWorkflowId(runId);
	}

	public Map<String, Long> activeBindings() {
		return Map.copyOf(workflowIdByRunId);
	}
}