package com.hs.research.app.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.pgvector.PgVectorEmbeddingStore;

/** Shared LangChain4j pgvector store wiring (Flyway owns DDL). */
@Component
public class PgVectorEmbeddingStoreFactory {

	private final String host;
	private final int port;
	private final String database;
	private final String user;
	private final String password;
	private final int dimension;

	public PgVectorEmbeddingStoreFactory(
			@Value("${app.pgvector.host}") String host,
			@Value("${app.pgvector.port}") int port,
			@Value("${app.pgvector.database}") String database,
			@Value("${app.pgvector.user}") String user,
			@Value("${app.pgvector.password}") String password,
			@Value("${app.pgvector.dimension}") int dimension) {
		this.host = host;
		this.port = port;
		this.database = database;
		this.user = user;
		this.password = password;
		this.dimension = dimension;
	}

	public EmbeddingStore<TextSegment> create(String table) {
		return PgVectorEmbeddingStore.builder()
				.host(host)
				.port(port)
				.database(database)
				.user(user)
				.password(password)
				.table(table)
				.dimension(dimension)
				.createTable(false)
				.build();
	}
}