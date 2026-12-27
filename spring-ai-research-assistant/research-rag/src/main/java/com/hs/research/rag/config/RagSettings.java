package com.hs.research.rag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

@Data
@ConfigurationProperties(prefix = "app.rag")
public class RagSettings {

	/** When true, loads sample-ai-research.txt if the embeddings table is empty. */
	private boolean bootstrapSampleKb = true;

	/**
	 * When true, answers must be grounded in retrieved KB chunks only (no general world knowledge).
	 */
	private boolean strictKnowledgeBaseOnly = true;

	/** Minimum vector similarity (0–1) when {@link #strictKnowledgeBaseOnly} is enabled. */
	private double minVectorScore = 0.45;

	/** Minimum LLM re-rank score (1–10) when {@link #strictKnowledgeBaseOnly} is enabled. */
	private int minRerankScore = 7;

	public double effectiveMinVectorScore() {
		return strictKnowledgeBaseOnly ? minVectorScore : 0.25;
	}

	public int effectiveMinRerankScore() {
		return strictKnowledgeBaseOnly ? minRerankScore : 1;
	}
}