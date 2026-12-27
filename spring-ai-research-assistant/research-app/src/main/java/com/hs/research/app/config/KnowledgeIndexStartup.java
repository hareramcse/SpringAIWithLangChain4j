package com.hs.research.app.config;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hs.research.agents.service.DocumentIngestionService;
import com.hs.research.rag.rag.BM25Retriever;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.segment.TextSegment;
import lombok.extern.slf4j.Slf4j;

/**
 * Keeps hybrid RAG usable across restarts: BM25 is in-memory only, so we rebuild it from pgvector.
 * Optionally seeds the bundled sample knowledge base when the embeddings table is empty.
 */
@Slf4j
@Component
public class KnowledgeIndexStartup {

	public KnowledgeIndexStartup(
			JdbcTemplate jdbcTemplate,
			BM25Retriever bm25Retriever,
			DocumentIngestionService documentIngestionService) {
		this.jdbcTemplate = jdbcTemplate;
		this.bm25Retriever = bm25Retriever;
		this.documentIngestionService = documentIngestionService;
	}

	private static final String SAMPLE_RESOURCE = "knowledge-base/sample-ai-research.txt";

	private final JdbcTemplate jdbcTemplate;
	private final BM25Retriever bm25Retriever;
	private final DocumentIngestionService documentIngestionService;

	private final ObjectMapper objectMapper = new ObjectMapper();

	@Value("${app.pgvector.table:research_embeddings}")
	private String embeddingsTable;

	@Value("${app.rag.bootstrap-sample-kb:true}")
	private boolean bootstrapSampleKb;

	@Order(100)
	@EventListener(ApplicationReadyEvent.class)
	public void warmKnowledgeIndexes() {
		long rowCount = countEmbeddingRows();
		if (bootstrapSampleKb && rowCount == 0) {
			log.info("Embeddings table '{}' is empty — loading sample knowledge base", embeddingsTable);
			int chunks = documentIngestionService.ingestClasspathResource(SAMPLE_RESOURCE, "bootstrap");
			log.info("Sample knowledge base ingested: {} chunks", chunks);
			rowCount = countEmbeddingRows();
		}

		List<TextSegment> segments = loadSegmentsFromPgVector();
		bm25Retriever.rebuildIndex(segments);
		log.info("BM25 index synced from pgvector: {} segments ({} DB rows)", segments.size(), rowCount);
	}

	private long countEmbeddingRows() {
		try {
			Long count = jdbcTemplate.queryForObject(
					"SELECT COUNT(*) FROM " + embeddingsTable + " WHERE text IS NOT NULL AND text <> ''",
					Long.class);
			return count != null ? count : 0;
		} catch (Exception e) {
			log.warn("Could not count embeddings in {}: {}", embeddingsTable, e.getMessage());
			return 0;
		}
	}

	private List<TextSegment> loadSegmentsFromPgVector() {
		String sql = "SELECT text, metadata FROM " + embeddingsTable
				+ " WHERE text IS NOT NULL AND text <> ''";
		try {
			return jdbcTemplate.query(sql, (rs, rowNum) -> {
				String text = rs.getString("text");
				String metadataJson = rs.getString("metadata");
				Metadata metadata = parseMetadata(metadataJson);
				return TextSegment.from(text, metadata);
			});
		} catch (Exception e) {
			log.warn("Could not load segments from {} for BM25 rebuild: {}", embeddingsTable, e.getMessage());
			return List.of();
		}
	}

	private Metadata parseMetadata(String metadataJson) {
		if (metadataJson == null || metadataJson.isBlank()) {
			return Metadata.from(Map.of());
		}
		try {
			Map<String, String> map = objectMapper.readValue(metadataJson, new TypeReference<>() {});
			return Metadata.from(map);
		} catch (Exception e) {
			return Metadata.from(Map.of());
		}
	}
}