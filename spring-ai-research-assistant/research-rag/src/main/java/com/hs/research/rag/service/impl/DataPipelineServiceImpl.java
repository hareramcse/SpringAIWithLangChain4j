package com.hs.research.rag.service.impl;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.hs.research.rag.data.DocumentVersion;
import com.hs.research.rag.data.DocumentVersionRepository;
import com.hs.research.rag.rag.BM25Retriever;
import com.hs.research.rag.service.ChunkingService;
import com.hs.research.rag.service.DataCleaningService;
import com.hs.research.rag.service.DataPipelineService;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class DataPipelineServiceImpl implements DataPipelineService {

	private final DataCleaningService cleaningService;
	private final ChunkingService chunkingService;
	private final EmbeddingModel embeddingModel;
	private final EmbeddingStore<TextSegment> embeddingStore;
	private final BM25Retriever bm25Retriever;
	private final DocumentVersionRepository versionRepo;

	private final AtomicLong totalIngested = new AtomicLong(0);
	private final AtomicLong totalDeduplicated = new AtomicLong(0);
	private final AtomicLong totalRejected = new AtomicLong(0);

	public DataPipelineServiceImpl(
			DataCleaningService cleaningService,
			ChunkingService chunkingService,
			EmbeddingModel embeddingModel,
			@Qualifier("researchEmbeddingStore") EmbeddingStore<TextSegment> embeddingStore,
			BM25Retriever bm25Retriever,
			DocumentVersionRepository versionRepo) {
		this.cleaningService = cleaningService;
		this.chunkingService = chunkingService;
		this.embeddingModel = embeddingModel;
		this.embeddingStore = embeddingStore;
		this.bm25Retriever = bm25Retriever;
		this.versionRepo = versionRepo;
	}

	@Override
	public PipelineResult ingest(String text, String source, String category) {
		log.info("Data pipeline started for source: '{}'", source);

		if (text == null || text.isBlank()) {
			totalRejected.incrementAndGet();
			return new PipelineResult(false, "REJECTED", 0, "Empty input");
		}

		DataCleaningService.CleaningResult cleaned = cleaningService.clean(text);
		if (cleaned.quality().score() < 0.3) {
			totalRejected.incrementAndGet();
			log.warn("Content rejected due to low quality: {} ({})", cleaned.quality().grade(), cleaned.quality().issue());
			return new PipelineResult(false, "REJECTED", 0,
					"Low quality: " + cleaned.quality().grade() + " — " + cleaned.quality().issue());
		}

		if (versionRepo.existsByContentHash(cleaned.contentHash())) {
			totalDeduplicated.incrementAndGet();
			log.info("Duplicate content detected for source '{}', skipping", source);
			return new PipelineResult(false, "DUPLICATE", 0, "Content already exists in the knowledge base");
		}

		Map<String, String> metadata = Map.of(
				"source", source,
				"category", category != null ? category : "general",
				"ingested_at", String.valueOf(System.currentTimeMillis())
		);
		List<TextSegment> chunks = chunkingService.chunkTextWithMetadata(cleaned.cleanedText(), metadata);

		for (TextSegment chunk : chunks) {
			Embedding embedding = embeddingModel.embed(chunk.text()).content();
			embeddingStore.add(embedding, chunk);
		}

		bm25Retriever.addToIndex(chunks);

		int version = versionRepo.findBySourceAndStatus(source, DocumentVersion.VersionStatus.ACTIVE)
				.map(v -> {
					v.setStatus(DocumentVersion.VersionStatus.SUPERSEDED);
					v.setSupersededAt(Instant.now());
					versionRepo.save(v);
					return v.getVersion() + 1;
				})
				.orElse(1);

		versionRepo.save(DocumentVersion.builder()
				.source(source)
				.contentHash(cleaned.contentHash())
				.version(version)
				.embeddingModel("text-embedding-3-small")
				.chunkCount(chunks.size())
				.category(category != null ? category : "general")
				.status(DocumentVersion.VersionStatus.ACTIVE)
				.createdAt(Instant.now())
				.originalSizeBytes(text.length())
				.cleanedSizeBytes(cleaned.cleanedText().length())
				.build());

		totalIngested.incrementAndGet();
		log.info("Pipeline complete: source='{}', version={}, chunks={}", source, version, chunks.size());
		return new PipelineResult(true, "INGESTED", chunks.size(),
				"Version " + version + ", quality=" + String.format("%.2f", cleaned.quality().score()));
	}

	@Override
	public PipelineStats getStats() {
		return new PipelineStats(
				totalIngested.get(), totalDeduplicated.get(), totalRejected.get(),
				versionRepo.findByStatus(DocumentVersion.VersionStatus.ACTIVE).size(),
				bm25Retriever.getIndexSize()
		);
	}
}