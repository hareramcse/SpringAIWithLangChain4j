package com.hs.spring_ai_research.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.langchain4j.observation.listener.ObservationChatModelListener;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;

/**
 * Registers LangChain4j's official {@link ObservationChatModelListener} so every {@code ChatModel}
 * bean gets GenAI spans and Micrometer metrics (see LangChain4j observability docs).
 * Spans export to Langfuse when {@code LANGFUSE_OTLP_ENABLED=true} and OTLP headers are set
 * ({@code management.opentelemetry.tracing.export.otlp} in {@code application.yaml}).
 */
@Configuration
public class LangChain4jObservationConfig {

	@Bean
	ObservationChatModelListener observationChatModelListener(
			ObservationRegistry observationRegistry,
			MeterRegistry meterRegistry) {
		return new ObservationChatModelListener(observationRegistry, meterRegistry);
	}
}