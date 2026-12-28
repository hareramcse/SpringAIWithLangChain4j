package com.hs.research.app.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Configuration
public class CacheConfig {

	@Bean("cacheEmbeddingStore")
	public EmbeddingStore<TextSegment> cacheEmbeddingStore(
			PgVectorEmbeddingStoreFactory pgVectorFactory,
			@Value("${app.cache.table}") String table) {
		log.info("Semantic cache embedding store table={}", table);
		return pgVectorFactory.create(table);
	}
}