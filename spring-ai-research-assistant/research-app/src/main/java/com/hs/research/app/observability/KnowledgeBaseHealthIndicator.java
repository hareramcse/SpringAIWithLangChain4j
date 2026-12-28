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
		var builder = Health.up()
				.withDetail("knowledgeBase", report.status())
				.withDetail("chunks", report.chunkCount())
				.withDetail("embeddingModel", report.configuredEmbeddingModel());
		if (!"HEALTHY".equals(report.status())) {
			builder.withDetail("message", report.message());
		}
		return builder.build();
	}
}