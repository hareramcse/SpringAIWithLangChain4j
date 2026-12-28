package com.hs.research.app.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Configuration
public class RagConfig {

	@Bean("researchEmbeddingStore")
	public EmbeddingStore<TextSegment> researchEmbeddingStore(
			PgVectorEmbeddingStoreFactory pgVectorFactory,
			@Value("${app.pgvector.table}") String table) {
		log.info("Knowledge base embedding store table={}", table);
		return pgVectorFactory.create(table);
	}

	@Bean
	public ContentRetriever contentRetriever(
			EmbeddingStore<TextSegment> researchEmbeddingStore,
			EmbeddingModel embeddingModel) {
		return EmbeddingStoreContentRetriever.builder()
				.embeddingStore(researchEmbeddingStore)
				.embeddingModel(embeddingModel)
				.maxResults(10)
				.minScore(0.5)
				.build();
	}
}