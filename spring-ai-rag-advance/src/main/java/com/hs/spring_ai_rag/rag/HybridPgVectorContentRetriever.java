package com.hs.spring_ai_rag.rag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hs.spring_ai_rag.config.AppPgVectorProperties;
import com.hs.spring_ai_rag.config.AppRagProperties;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Query;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;

public final class HybridPgVectorContentRetriever implements ContentRetriever {

	private static final Logger log = LoggerFactory.getLogger(HybridPgVectorContentRetriever.class);

	private static final Pattern SQL_IDENTIFIER = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*$");

	private static final Set<String> ALLOWED_TEXT_SEARCH_CONFIGS = Set.of("simple", "english", "german", "spanish",
			"french", "italian", "portuguese", "dutch", "swedish", "norwegian", "danish", "finnish", "hungarian",
			"russian", "turkish");

	private final EmbeddingStore<TextSegment> embeddingStore;
	private final EmbeddingModel embeddingModel;
	private final JdbcTemplate jdbcTemplate;
	private final ObjectMapper objectMapper;
	private final AppPgVectorProperties pg;
	private final AppRagProperties rag;
	private final int maxChunksToRetrieve;

	public HybridPgVectorContentRetriever(
			EmbeddingStore<TextSegment> embeddingStore,
			EmbeddingModel embeddingModel,
			JdbcTemplate jdbcTemplate,
			ObjectMapper objectMapper,
			AppPgVectorProperties pg,
			AppRagProperties rag,
			int maxChunksToRetrieve) {
		this.embeddingStore = embeddingStore;
		this.embeddingModel = embeddingModel;
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
		this.pg = pg;
		this.rag = rag;
		this.maxChunksToRetrieve = maxChunksToRetrieve;
	}

	@Override
	public List<Content> retrieve(Query query) {
		String queryText = query.text();
		if (queryText == null || queryText.isBlank()) {
			return List.of();
		}
		assertSafeDynamicSqlLiterals();

		Embedding questionEmbedding = embeddingModel.embed(queryText).content();
		var retrievalSettings = rag.retrieval();

		int vectorCap = Math.max(0, pg.hybridVectorMaxResults());
		int keywordCap = Math.max(0, pg.hybridKeywordMaxResults());

		List<Content> vectorMatches = vectorCap > 0
				? searchVector(questionEmbedding, vectorCap, retrievalSettings.minScore())
				: List.of();
		List<Content> keywordMatches = keywordCap > 0 ? searchKeyword(queryText, keywordCap) : List.of();

		List<Content> merged = mergeDistinctChunkTextPreservingVectorFirst(vectorMatches, keywordMatches);
		return merged.stream().limit(maxChunksToRetrieve).toList();
	}

	private List<Content> searchVector(Embedding questionEmbedding, int limit, double minScore) {
		var embeddingSearchRequest = EmbeddingSearchRequest.builder().queryEmbedding(questionEmbedding).maxResults(limit)
				.minScore(minScore).build();
		List<Content> out = new ArrayList<>();
		for (var match : embeddingStore.search(embeddingSearchRequest).matches()) {
			if (match.embedded() != null) {
				out.add(Content.from(match.embedded()));
			}
		}
		return out;
	}

	private List<Content> searchKeyword(String queryText, int rowLimit) {
		try {
			String sql = buildRankedFullTextSearchSql();
			return jdbcTemplate.query(
					sql,
					(rs, rowNum) -> {
						String text = rs.getString("text");
						if (text == null || text.isBlank()) {
							return null;
						}
						Metadata meta = parseMetadataFromRow(rs);
						return Content.from(TextSegment.from(text, meta));
					},
					queryText,
					queryText,
					rowLimit)
					.stream()
					.filter(Objects::nonNull)
					.toList();
		}
		catch (DataAccessException e) {
			log.warn("Keyword FTS search failed (run Flyway migrations for text_tsv?): {}", e.getMessage());
			return List.of();
		}
	}

	static List<Content> mergeDistinctChunkTextPreservingVectorFirst(List<Content> vectorMatches,
			List<Content> keywordMatches) {
		LinkedHashMap<String, Content> byNormalizedText = new LinkedHashMap<>();
		for (Content c : vectorMatches) {
			byNormalizedText.putIfAbsent(normalizedChunkText(c), c);
		}
		for (Content c : keywordMatches) {
			byNormalizedText.putIfAbsent(normalizedChunkText(c), c);
		}
		return List.copyOf(byNormalizedText.values());
	}

	private static String normalizedChunkText(Content content) {
		return content.textSegment().text().trim();
	}

	private void assertSafeDynamicSqlLiterals() {
		requireSqlIdentifier("table", pg.table());
		requireSqlIdentifier("tsv-column", pg.tsvColumn());
		requireRegconfig(pg.textSearchConfig());
	}

	private static void requireSqlIdentifier(String name, String value) {
		if (value == null || !SQL_IDENTIFIER.matcher(value).matches()) {
			throw new IllegalArgumentException("invalid identifier");
		}
	}

	private static void requireRegconfig(String textSearchConfig) {
		if (textSearchConfig == null || textSearchConfig.isBlank()) {
			throw new IllegalArgumentException("invalid text-search-config");
		}
		String normalized = textSearchConfig.trim().toLowerCase(Locale.ROOT);
		if (!ALLOWED_TEXT_SEARCH_CONFIGS.contains(normalized)) {
			throw new IllegalArgumentException("invalid text-search-config");
		}
	}

	private String buildRankedFullTextSearchSql() {
		String reg = pg.textSearchConfig().trim().toLowerCase(Locale.ROOT);
		return "SELECT text, metadata FROM "
				+ pg.table()
				+ " WHERE "
				+ pg.tsvColumn()
				+ " @@ plainto_tsquery('"
				+ reg
				+ "', ?) ORDER BY ts_rank_cd("
				+ pg.tsvColumn()
				+ ", plainto_tsquery('"
				+ reg
				+ "', ?)) DESC LIMIT ?";
	}

	private Metadata parseMetadataFromRow(java.sql.ResultSet rs) {
		try {
			String json = rs.getString("metadata");
			if (json == null || json.isBlank()) {
				return Metadata.from(Map.of());
			}
			Map<String, Object> map = objectMapper.readValue(json, new TypeReference<>() {});
			return Metadata.from(map);
		}
		catch (Exception e) {
			return Metadata.from(Map.of());
		}
	}
}