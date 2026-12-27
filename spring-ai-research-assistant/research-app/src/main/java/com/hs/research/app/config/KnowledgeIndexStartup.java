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
import com.hs.research.rag.rag.BM25Retriever;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.segment.TextSegment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Rebuilds in-memory BM25 from pgvector on startup (BM25 is not persisted). */
@Slf4j
@Component
@RequiredArgsConstructor
public class KnowledgeIndexStartup {

	private final JdbcTemplate jdbcTemplate;
	private final BM25Retriever bm25Retriever;
	private final ObjectMapper objectMapper = new ObjectMapper();

	@Value("${app.pgvector.table:research_embeddings}")
	private String embeddingsTable;

	@Order(100)
	@EventListener(ApplicationReadyEvent.class)
	public void warmKnowledgeIndexes() {
		long rowCount = countEmbeddingRows();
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