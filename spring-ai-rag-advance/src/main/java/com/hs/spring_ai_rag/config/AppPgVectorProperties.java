package com.hs.spring_ai_rag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.pgvector")
public record AppPgVectorProperties(
		String host,
		int port,
		String database,
		String user,
		String password,
		String table,
		int dimension,
		String textSearchConfig,
		String tsvColumn,
		boolean hybridRetrieval,
		int hybridVectorMaxResults,
		int hybridKeywordMaxResults) {

	public AppPgVectorProperties {
		if (textSearchConfig == null || textSearchConfig.isBlank()) {
			textSearchConfig = "simple";
		}
		if (tsvColumn == null || tsvColumn.isBlank()) {
			tsvColumn = "text_tsv";
		}
	}
}