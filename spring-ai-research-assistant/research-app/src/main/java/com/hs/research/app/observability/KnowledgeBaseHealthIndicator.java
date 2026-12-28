package com.hs.research.app.observability;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

import com.hs.research.rag.service.IndexHealthService;

@Component
public class KnowledgeBaseHealthIndicator implements HealthIndicator {

	private final IndexHealthService indexHealth;
	private final String embeddingModel;

	public KnowledgeBaseHealthIndicator(
			IndexHealthService indexHealth,
			@Value("${langchain4j.open-ai.embedding-model.model-name}") String embeddingModel) {
		this.indexHealth = indexHealth;
		this.embeddingModel = embeddingModel;
	}

	@Override
	public Health health() {
		var report = indexHealth.getIndexHealth(embeddingModel);
		if ("HEALTHY".equals(report.status())) {
			return Health.up()
					.withDetail("chunks", report.chunkCount())
					.withDetail("embeddingModel", report.configuredEmbeddingModel())
					.build();
		}
		return Health.outOfService()
				.withDetail("chunks", report.chunkCount())
				.withDetail("embeddingModel", report.configuredEmbeddingModel())
				.withDetail("message", report.message())
				.build();
	}
}