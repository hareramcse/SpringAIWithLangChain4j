package com.hs.research.rag.service.impl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.hs.research.common.observability.ResearchObservability;
import com.hs.research.rag.rag.ContextualCompressor;
import com.hs.research.rag.rag.HybridRetriever;
import com.hs.research.rag.rag.MetadataFilter;
import com.hs.research.rag.rag.QueryPlanner;
import com.hs.research.rag.service.AdvancedRagService;
import com.hs.research.rag.service.RankedSegment;
import com.hs.research.rag.service.ReRankingService;

import dev.langchain4j.data.segment.TextSegment;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class AdvancedRagServiceImpl implements AdvancedRagService {

	private final HybridRetriever hybridRetriever;
	private final QueryPlanner queryPlanner;
	private final MetadataFilter metadataFilter;
	private final ReRankingService reRankingService;
	private final ContextualCompressor contextualCompressor;
	private final boolean strictKnowledgeBaseOnly;
	private final int minRerankScore;
	private final ResearchObservability observability;

	public AdvancedRagServiceImpl(
			HybridRetriever hybridRetriever,
			QueryPlanner queryPlanner,
			MetadataFilter metadataFilter,
			ReRankingService reRankingService,
			ContextualCompressor contextualCompressor,
			ObjectProvider<ResearchObservability> observability,
			@Value("${app.rag.strict-knowledge-base-only}") boolean strictKnowledgeBaseOnly,
			@Value("${app.rag.min-rerank-score}") int minRerankScore) {
		this.hybridRetriever = hybridRetriever;
		this.queryPlanner = queryPlanner;
		this.metadataFilter = metadataFilter;
		this.reRankingService = reRankingService;
		this.contextualCompressor = contextualCompressor;
		this.strictKnowledgeBaseOnly = strictKnowledgeBaseOnly;
		this.minRerankScore = minRerankScore;
		this.observability = observability.getIfAvailable(() -> ResearchObservability.NOOP);
	}

	private static final int INITIAL_RETRIEVAL_COUNT = 15;
	private static final int RERANK_TOP_K = 5;

	@Override
	public List<TextSegment> retrieve(String query) {
		return retrieve(query, MetadataFilter.FilterCriteria.none());
	}

	@Override
	public List<TextSegment> retrieve(String query, MetadataFilter.FilterCriteria filters) {
		long start = System.nanoTime();
		log.debug("Advanced RAG start query='{}'", query);

		QueryPlanner.QueryPlan plan = queryPlanner.plan(query);
		log.debug("Query plan rewritten='{}' subQueries={}", plan.rewrittenQuery(), plan.subQueries().size());

		Map<String, TextSegment> deduplicated = new LinkedHashMap<>();
		for (String subQuery : plan.subQueries()) {
			List<TextSegment> hybridResults = hybridRetriever.retrieve(subQuery, INITIAL_RETRIEVAL_COUNT);
			for (TextSegment seg : hybridResults) {
				deduplicated.putIfAbsent(seg.text(), seg);
			}
		}
		List<TextSegment> retrieved = new ArrayList<>(deduplicated.values());
		log.debug("Hybrid retrieval {} segments from {} sub-queries",
				retrieved.size(), plan.subQueries().size());

		if (retrieved.isEmpty()) {
			log.warn("No segments retrieved — pipeline returning empty");
			observability.onRagRetrieveFinished(0, System.nanoTime() - start);
			return retrieved;
		}

		retrieved = metadataFilter.applyFilters(retrieved, filters);
		log.debug("Metadata filter {} segments", retrieved.size());

		if (retrieved.isEmpty()) {
			observability.onRagRetrieveFinished(0, System.nanoTime() - start);
			return retrieved;
		}

		List<TextSegment> reRanked = applyRelevanceThreshold(
				reRankingService.rank(query, retrieved, RERANK_TOP_K));
		log.debug("Re-rank {} segments strictKb={} minScore>={}",
				reRanked.size(), strictKnowledgeBaseOnly,
				strictKnowledgeBaseOnly ? minRerankScore : 1);

		if (reRanked.isEmpty()) {
			log.warn("No segments passed relevance threshold — pipeline returning empty");
			observability.onRagRetrieveFinished(0, System.nanoTime() - start);
			return List.of();
		}

		List<TextSegment> compressed = contextualCompressor.compress(query, reRanked);
		if (compressed.isEmpty() && !reRanked.isEmpty()) {
			log.warn("Contextual compression removed all segments; using re-ranked chunks as fallback");
			compressed = reRanked;
		}
		log.debug("Compression {} segments", compressed.size());

		log.info("RAG retrieve done: {} hybrid → {} rerank → {} out",
				retrieved.size(), reRanked.size(), compressed.size());
		observability.onRagRetrieveFinished(compressed.size(), System.nanoTime() - start);
		return compressed;
	}

	@Override
	public List<TextSegment> retrieveWithoutCompression(String query) {
		Map<String, TextSegment> deduplicated = new LinkedHashMap<>();
		List<TextSegment> hybridResults = hybridRetriever.retrieve(query, INITIAL_RETRIEVAL_COUNT);
		for (TextSegment seg : hybridResults) {
			deduplicated.putIfAbsent(seg.text(), seg);
		}
		List<TextSegment> retrieved = new ArrayList<>(deduplicated.values());
		return applyRelevanceThreshold(reRankingService.rank(query, retrieved, RERANK_TOP_K));
	}

	private List<TextSegment> applyRelevanceThreshold(List<RankedSegment> ranked) {
		int minScore = strictKnowledgeBaseOnly ? minRerankScore : 1;
		return ranked.stream()
				.filter(r -> r.score() >= minScore)
				.map(RankedSegment::segment)
				.toList();
	}

	@Override
	public List<TextSegment> retrieveCorrective(String retrievalQuery, String originalQuestion) {
		Map<String, TextSegment> deduped = new LinkedHashMap<>();
		for (TextSegment segment : retrieve(retrievalQuery)) {
			deduped.putIfAbsent(segment.text(), segment);
		}
		if (!retrievalQuery.equals(originalQuestion)) {
			for (TextSegment segment : retrieve(originalQuestion)) {
				deduped.putIfAbsent(segment.text(), segment);
			}
		}
		return new ArrayList<>(deduped.values());
	}

	@Override
	public String formatAsContext(List<TextSegment> segments) {
		return segments.stream()
				.map(s -> {
					String source = s.metadata().getString("source");
					String sourceInfo = source != null ? " [Source: " + source + "]" : "";
					return s.text() + sourceInfo;
				})
				.collect(Collectors.joining("\n\n---\n\n"));
	}
}