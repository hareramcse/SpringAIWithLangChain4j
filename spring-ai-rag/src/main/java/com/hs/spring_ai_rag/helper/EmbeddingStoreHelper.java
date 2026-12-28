package com.hs.spring_ai_rag.helper;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;

@Component
public class EmbeddingStoreHelper {

	private static final Logger log = LoggerFactory.getLogger(EmbeddingStoreHelper.class);

	private final EmbeddingStore<TextSegment> embeddingStore;
	private final EmbeddingModel embeddingModel;

	public EmbeddingStoreHelper(EmbeddingStore<TextSegment> embeddingStore, EmbeddingModel embeddingModel) {
		this.embeddingStore = embeddingStore;
		this.embeddingModel = embeddingModel;
	}

	public void embedAndStore(List<TextSegment> segments) {
		if (segments.isEmpty()) {
			return;
		}
		var embeddings = embeddingModel.embedAll(segments).content();
		embeddingStore.addAll(embeddings, segments);
		log.info("Stored {} embeddings.", segments.size());
	}

	public boolean hasExistingData() {
		var probe = embeddingModel.embed("test").content();
		var request = EmbeddingSearchRequest.builder()
				.queryEmbedding(probe)
				.maxResults(1)
				.minScore(0.0)
				.build();
		return !embeddingStore.search(request).matches().isEmpty();
	}

}