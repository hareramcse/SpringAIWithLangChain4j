package com.hs.research.infra.service.impl;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hs.research.common.dto.CachedResearchPayload;
import com.hs.research.infra.service.SemanticCacheService;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class SemanticCacheServiceImpl implements SemanticCacheService {

	private static final String META_PAYLOAD = "payload";
	private static final String META_RESPONSE_LEGACY = "response";

	private final ObjectMapper objectMapper;
	private final EmbeddingStore<TextSegment> cacheStore;
	private final EmbeddingModel embeddingModel;
	private final double similarityThreshold;
	private final boolean enabled;

	private final AtomicLong hits = new AtomicLong(0);
	private final AtomicLong misses = new AtomicLong(0);

	public SemanticCacheServiceImpl(
			ObjectMapper objectMapper,
			@Qualifier("cacheEmbeddingStore") EmbeddingStore<TextSegment> cacheStore,
			EmbeddingModel embeddingModel,
			@Value("${app.cache.similarity-threshold}") double similarityThreshold,
			@Value("${app.cache.enabled}") boolean enabled) {
		this.objectMapper = objectMapper;
		this.cacheStore = cacheStore;
		this.embeddingModel = embeddingModel;
		this.similarityThreshold = similarityThreshold;
		this.enabled = enabled;
	}

	@Override
	public Optional<CachedResearchPayload> lookup(String query) {
		if (!enabled) {
			return Optional.empty();
		}
		Embedding queryEmbedding = embeddingModel.embed(query).content();
		EmbeddingSearchRequest searchRequest = EmbeddingSearchRequest.builder()
				.queryEmbedding(queryEmbedding)
				.maxResults(1)
				.minScore(similarityThreshold)
				.build();
		List<EmbeddingMatch<TextSegment>> matches = cacheStore.search(searchRequest).matches();

		if (!matches.isEmpty()) {
			EmbeddingMatch<TextSegment> match = matches.get(0);
			Optional<CachedResearchPayload> payload = decodePayload(match.embedded().metadata());
			if (payload.isPresent()) {
				hits.incrementAndGet();
				log.info("CACHE HIT (similarity={}) for query: '{}'",
						String.format("%.4f", match.score()), truncate(query, 50));
				return payload;
			}
		}

		misses.incrementAndGet();
		log.debug("CACHE MISS for query: '{}'", truncate(query, 50));
		return Optional.empty();
	}

	@Override
	public void store(String query, CachedResearchPayload payload) {
		if (!enabled || payload == null || payload.report() == null || payload.report().isBlank()) {
			return;
		}
		Metadata metadata = new Metadata();
		metadata.put(META_PAYLOAD, writePayload(payload));
		metadata.put("cached_at", String.valueOf(System.currentTimeMillis()));

		TextSegment segment = TextSegment.from(query, metadata);
		Embedding embedding = embeddingModel.embed(query).content();
		cacheStore.add(embedding, segment);

		log.info("Cached full research payload for query: '{}'", truncate(query, 50));
	}

	private Optional<CachedResearchPayload> decodePayload(Metadata metadata) {
		if (metadata == null) {
			return Optional.empty();
		}
		String json = metadata.getString(META_PAYLOAD);
		if (json != null && !json.isBlank()) {
			try {
				return Optional.of(objectMapper.readValue(json, CachedResearchPayload.class));
			} catch (JsonProcessingException e) {
				log.warn("Invalid cached payload JSON, trying legacy response field: {}", e.getMessage());
			}
		}
		String legacyReport = metadata.getString(META_RESPONSE_LEGACY);
		if (legacyReport != null && !legacyReport.isBlank()) {
			return Optional.of(CachedResearchPayload.legacyReportOnly(legacyReport));
		}
		return Optional.empty();
	}

	private String writePayload(CachedResearchPayload payload) {
		try {
			return objectMapper.writeValueAsString(payload);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException("Failed to serialize cache payload", e);
		}
	}

	@Override
	public CacheStats getStats() {
		return new CacheStats(hits.get(), misses.get(), enabled);
	}

	@Override
	public void clearStats() {
		hits.set(0);
		misses.set(0);
	}

	private String truncate(String text, int maxLength) {
		return text.length() <= maxLength ? text : text.substring(0, maxLength) + "...";
	}
}