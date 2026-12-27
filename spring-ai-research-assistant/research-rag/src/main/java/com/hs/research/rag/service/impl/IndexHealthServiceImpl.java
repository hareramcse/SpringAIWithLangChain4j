package com.hs.research.rag.service.impl;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.hs.research.rag.service.IndexHealthService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class IndexHealthServiceImpl implements IndexHealthService {

	private final JdbcTemplate jdbcTemplate;

	@Value("${app.pgvector.table}")
	private String embeddingTable;

	@Override
	public IndexHealth getIndexHealth(String configuredEmbeddingModel) {
		String table = safeTableName(embeddingTable);
		Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
		long chunks = count != null ? count : 0L;
		String status = chunks > 0 ? "HEALTHY" : "EMPTY";
		String message = chunks > 0
				? chunks + " embedded chunk(s) in " + table
				: "No chunks in vector store — ingest documents via /api/documents/*";
		log.debug("Index health: chunks={}, model={}, status={}", chunks, configuredEmbeddingModel, status);
		return new IndexHealth(chunks, configuredEmbeddingModel, status, message);
	}

	private static String safeTableName(String table) {
		if (table == null || !table.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
			throw new IllegalStateException("Invalid app.pgvector.table: " + table);
		}
		return table;
	}
}