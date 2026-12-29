package com.hs.research.app.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.langchain4j.observation.listener.ObservationChatModelListener;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;

/**
 * Registers LangChain4j's official {@link ObservationChatModelListener} so every {@code ChatModel}
 * bean gets GenAI spans and Micrometer metrics (see LangChain4j observability docs).
 * Spans export to Langfuse via OTLP when {@code LANGFUSE_ENABLED=true}
 * ({@code LANGFUSE_SECRET_KEY}, {@code LANGFUSE_PROJECT_ID}, {@code LANGFUSE_BASE_URL} in {@code application.yml}).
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