package com.hs.research.agents.service.impl;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.hs.research.common.observability.ResearchObservability;
import org.springframework.web.multipart.MultipartFile;

import com.hs.research.agents.service.DocumentIngestResult;
import com.hs.research.agents.service.DocumentIngestionService;
import com.hs.research.rag.ingest.ContentFingerprint;
import com.hs.research.rag.ingest.DocumentIngestRegistry;
import com.hs.research.rag.ingest.DocumentIngestRegistry.Entry;
import com.hs.research.rag.rag.BM25Retriever;
import com.hs.research.rag.service.ChunkingService;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.parser.apache.tika.ApacheTikaDocumentParser;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class DocumentIngestionServiceImpl implements DocumentIngestionService {

	private final ChunkingService chunkingService;
	private final EmbeddingModel embeddingModel;
	private final EmbeddingStore<TextSegment> embeddingStore;
	private final BM25Retriever bm25Retriever;
	private final DocumentIngestRegistry ingestRegistry;
	private final ApacheTikaDocumentParser documentParser;
	private final ResearchObservability observability;

	public DocumentIngestionServiceImpl(
			ChunkingService chunkingService,
			EmbeddingModel embeddingModel,
			@Qualifier("researchEmbeddingStore") EmbeddingStore<TextSegment> embeddingStore,
			BM25Retriever bm25Retriever,
			DocumentIngestRegistry ingestRegistry,
			ObjectProvider<ResearchObservability> observability) {
		this.chunkingService = chunkingService;
		this.embeddingModel = embeddingModel;
		this.embeddingStore = embeddingStore;
		this.bm25Retriever = bm25Retriever;
		this.ingestRegistry = ingestRegistry;
		this.documentParser = new ApacheTikaDocumentParser();
		this.observability = observability.getIfAvailable(() -> ResearchObservability.NOOP);
	}

	@Override
	public DocumentIngestResult ingestFile(MultipartFile file, String category) {
		try (InputStream is = file.getInputStream()) {
			Document document = documentParser.parse(is);
			String source = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload";

			Optional<DocumentIngestResult> skip = skipIfDuplicate(document.text(), source);
			if (skip.isPresent()) {
				return skip.get();
			}

			String contentHash = ContentFingerprint.sha256NormalizedText(document.text());
			document.metadata().put("source", source);
			document.metadata().put("category", category);
			document.metadata().put("content_type", file.getContentType());
			document.metadata().put("content_hash", contentHash);
			document.metadata().put("ingested_at", String.valueOf(System.currentTimeMillis()));

			List<TextSegment> chunks = chunkingService.chunkDocument(document);
			tagChunks(chunks, contentHash);
			storeChunks(chunks);
			bm25Retriever.addToIndex(chunks);
			ingestRegistry.register(contentHash, source, category, chunks.size());

			log.info("Ingested file '{}': {} chunks created (hash={})", source, chunks.size(), contentHash);
			observability.onIngestedChunks(chunks.size());
			return DocumentIngestResult.created(chunks.size(), source);
		} catch (IOException e) {
			throw new RuntimeException("Failed to ingest file: " + file.getOriginalFilename(), e);
		}
	}

	@Override
	public DocumentIngestResult ingestText(String text, String source, String category) {
		Optional<DocumentIngestResult> skip = skipIfDuplicate(text, source);
		if (skip.isPresent()) {
			return skip.get();
		}

		String contentHash = ContentFingerprint.sha256NormalizedText(text);
		Map<String, String> metadata = Map.of(
				"source", source,
				"category", category,
				"content_hash", contentHash,
				"ingested_at", String.valueOf(System.currentTimeMillis()));

		List<TextSegment> chunks = chunkingService.chunkTextWithMetadata(text, metadata);
		tagChunks(chunks, contentHash);
		storeChunks(chunks);
		bm25Retriever.addToIndex(chunks);
		ingestRegistry.register(contentHash, source, category, chunks.size());

		log.info("Ingested text from '{}': {} chunks created (hash={})", source, chunks.size(), contentHash);
		observability.onIngestedChunks(chunks.size());
		return DocumentIngestResult.created(chunks.size(), source);
	}

	private Optional<DocumentIngestResult> skipIfDuplicate(String rawText, String requestedSource) {
		if (rawText == null || rawText.isBlank()) {
			throw new IllegalArgumentException("Document has no extractable text");
		}
		String contentHash = ContentFingerprint.sha256NormalizedText(rawText);
		Optional<Entry> existing = ingestRegistry.findByContentHash(contentHash);
		if (existing.isEmpty()) {
			return Optional.empty();
		}
		Entry entry = existing.get();
		log.info("Skipping ingest for '{}' — identical content already indexed as '{}' ({} chunks)",
				requestedSource, entry.source(), entry.chunkCount());
		return Optional.of(DocumentIngestResult.duplicate(requestedSource, entry.source(), entry.chunkCount()));
	}

	private static void tagChunks(List<TextSegment> chunks, String contentHash) {
		for (TextSegment chunk : chunks) {
			chunk.metadata().put("content_hash", contentHash);
		}
	}

	private void storeChunks(List<TextSegment> chunks) {
		for (TextSegment chunk : chunks) {
			Embedding embedding = embeddingModel.embed(chunk.text()).content();
			embeddingStore.add(embedding, chunk);
		}
	}
}