package com.hs.research.app.observability;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.stereotype.Component;

import com.hs.research.common.observability.CostTracker;
import com.hs.research.infra.service.SemanticCacheService;
import com.hs.research.rag.service.IndexHealthService;

@Component
@Endpoint(id = "research")
public class ResearchActuatorEndpoint {

	private final CostTracker costTracker;
	private final SemanticCacheService cacheService;
	private final IndexHealthService indexHealth;
	private final String embeddingModel;

	public ResearchActuatorEndpoint(
			CostTracker costTracker,
			SemanticCacheService cacheService,
			IndexHealthService indexHealth,
			@Value("${langchain4j.open-ai.embedding-model.model-name}") String embeddingModel) {
		this.costTracker = costTracker;
		this.cacheService = cacheService;
		this.indexHealth = indexHealth;
		this.embeddingModel = embeddingModel;
	}

	@ReadOperation
	public Map<String, Object> snapshot() {
		var cost = costTracker.getSummary();
		var cache = cacheService.getStats();
		var index = indexHealth.getIndexHealth(embeddingModel);

		Map<String, Object> body = new LinkedHashMap<>();
		body.put("knowledgeBase", Map.of(
				"status", index.status(),
				"chunkCount", index.chunkCount(),
				"message", index.message()));
		body.put("semanticCache", Map.of(
				"enabled", cache.enabled(),
				"hits", cache.hits(),
				"misses", cache.misses()));
		body.put("llm", Map.of(
				"totalCostUsd", cost.totalCost(),
				"totalCalls", cost.totalCalls(),
				"inputTokens", cost.totalInputTokens(),
				"outputTokens", cost.totalOutputTokens(),
				"costByModel", cost.costByModel(),
				"costByOperation", cost.costByOperation()));
		body.put("note", "Prometheus: /actuator/prometheus | Traces: LANGFUSE_ENABLED + OTLP");
		return body;
	}
}