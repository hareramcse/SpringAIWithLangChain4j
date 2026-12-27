package com.hs.research.rag.ingest;

import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class DocumentIngestRegistry {

	private final JdbcTemplate jdbcTemplate;

	@PostConstruct
	void ensureTable() {
		jdbcTemplate.execute("""
				CREATE TABLE IF NOT EXISTS document_content_registry (
				    content_hash VARCHAR(64) PRIMARY KEY,
				    source VARCHAR(512) NOT NULL,
				    category VARCHAR(64) NOT NULL,
				    chunk_count INT NOT NULL,
				    ingested_at BIGINT NOT NULL
				)
				""");
	}

	public Optional<Entry> findByContentHash(String contentHash) {
		var rows = jdbcTemplate.query(
				"SELECT source, category, chunk_count, ingested_at FROM document_content_registry WHERE content_hash = ?",
				(rs, rowNum) -> new Entry(
						contentHash,
						rs.getString("source"),
						rs.getString("category"),
						rs.getInt("chunk_count"),
						rs.getLong("ingested_at")),
				contentHash);
		return rows.stream().findFirst();
	}

	public void register(String contentHash, String source, String category, int chunkCount) {
		jdbcTemplate.update(
				"INSERT INTO document_content_registry (content_hash, source, category, chunk_count, ingested_at) "
						+ "VALUES (?, ?, ?, ?, ?) ON CONFLICT (content_hash) DO NOTHING",
				contentHash, source, category, chunkCount, System.currentTimeMillis());
	}

	public record Entry(String contentHash, String source, String category, int chunkCount, long ingestedAt) {}
}