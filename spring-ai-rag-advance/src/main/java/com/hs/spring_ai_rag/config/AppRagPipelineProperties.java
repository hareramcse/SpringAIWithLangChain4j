package com.hs.spring_ai_rag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rag.pipeline")
public record AppRagPipelineProperties(
		boolean queryNormalizationEnabled,
		boolean contextCompressionEnabled,
		int maxInjectedContextChars) {
}