package com.hs.research.agents.service.impl;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.hs.research.rag.rag.BM25Retriever;
import com.hs.research.rag.service.ChunkingService;
import com.hs.research.agents.service.DocumentIngestionService;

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
	private final ApacheTikaDocumentParser documentParser;

	public DocumentIngestionServiceImpl(
			ChunkingService chunkingService,
			EmbeddingModel embeddingModel,
			@Qualifier("researchEmbeddingStore") EmbeddingStore<TextSegment> embeddingStore,
			BM25Retriever bm25Retriever) {
		this.chunkingService = chunkingService;
		this.embeddingModel = embeddingModel;
		this.embeddingStore = embeddingStore;
		this.bm25Retriever = bm25Retriever;
		this.documentParser = new ApacheTikaDocumentParser();
	}

	@Override
	public int ingestFile(MultipartFile file, String category) {
		try (InputStream is = file.getInputStream()) {
			Document document = documentParser.parse(is);

			document.metadata().put("source", file.getOriginalFilename());
			document.metadata().put("category", category);
			document.metadata().put("content_type", file.getContentType());
			document.metadata().put("ingested_at", String.valueOf(System.currentTimeMillis()));

			List<TextSegment> chunks = chunkingService.chunkDocument(document);
			storeChunks(chunks);
			bm25Retriever.addToIndex(chunks);

			log.info("Ingested file '{}': {} chunks created", file.getOriginalFilename(), chunks.size());
			return chunks.size();
		} catch (IOException e) {
			throw new RuntimeException("Failed to ingest file: " + file.getOriginalFilename(), e);
		}
	}

	@Override
	public int ingestText(String text, String source, String category) {
		Map<String, String> metadata = Map.of(
				"source", source,
				"category", category,
				"ingested_at", String.valueOf(System.currentTimeMillis())
		);

		List<TextSegment> chunks = chunkingService.chunkTextWithMetadata(text, metadata);
		storeChunks(chunks);
		bm25Retriever.addToIndex(chunks);

		log.info("Ingested text from '{}': {} chunks created", source, chunks.size());
		return chunks.size();
	}

	@Override
	public int ingestClasspathResource(String resourcePath, String category) {
		try (InputStream is = getClass().getClassLoader().getResourceAsStream(resourcePath)) {
			if (is == null) {
				log.warn("Resource not found: {}", resourcePath);
				return 0;
			}
			Document document = documentParser.parse(is);
			document.metadata().put("source", resourcePath);
			document.metadata().put("category", category);

			List<TextSegment> chunks = chunkingService.chunkDocument(document);
			storeChunks(chunks);
			bm25Retriever.addToIndex(chunks);

			log.info("Ingested classpath resource '{}': {} chunks", resourcePath, chunks.size());
			return chunks.size();
		} catch (IOException e) {
			throw new RuntimeException("Failed to ingest resource: " + resourcePath, e);
		}
	}

	private void storeChunks(List<TextSegment> chunks) {
		for (TextSegment chunk : chunks) {
			Embedding embedding = embeddingModel.embed(chunk.text()).content();
			embeddingStore.add(embedding, chunk);
		}
	}
}