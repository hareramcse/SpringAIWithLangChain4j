package com.hs.research.rag.service.impl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.hs.research.rag.service.RankedSegment;
import com.hs.research.rag.service.ReRankingService;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ReRankingServiceImpl implements ReRankingService {

	private final ChatModel fastModel;
	private final boolean strictKnowledgeBaseOnly;

	public ReRankingServiceImpl(
			@Qualifier("fastModel") ChatModel fastModel,
			@Value("${app.rag.strict-knowledge-base-only}") boolean strictKnowledgeBaseOnly) {
		this.fastModel = fastModel;
		this.strictKnowledgeBaseOnly = strictKnowledgeBaseOnly;
	}

	@Override
	public List<TextSegment> reRank(String query, List<TextSegment> candidates, int topK) {
		return rank(query, candidates, topK).stream()
				.map(RankedSegment::segment)
				.toList();
	}

	@Override
	public List<RankedSegment> rank(String query, List<TextSegment> candidates, int topK) {
		if (candidates.isEmpty()) {
			return List.of();
		}

		List<RankedSegment> scored = new ArrayList<>();
		for (TextSegment segment : candidates) {
			int score = scoreRelevance(query, segment.text());
			scored.add(new RankedSegment(segment, score));
		}

		scored.sort(Comparator.comparingInt(RankedSegment::score).reversed());

		List<RankedSegment> top = scored.stream().limit(topK).toList();
		log.info("Re-ranked {} candidates down to top-{}", candidates.size(), top.size());
		return top;
	}

	private int scoreRelevance(String query, String chunkText) {
		String prompt = """
				Rate how relevant the following text passage is to the query.
				Return ONLY a single integer from 1 to 10 (10 = highly relevant).

				Query: %s

				Passage: %s

				Score:""".formatted(query, truncate(chunkText, 500));

		try {
			String response = fastModel.chat(prompt).trim();
			String digits = response.replaceAll("[^0-9]", "");
			if (digits.isEmpty()) {
				throw new NumberFormatException("no digits in: " + response);
			}
			int score = Integer.parseInt(digits.length() > 2 ? digits.substring(0, 2) : digits);
			return Math.min(10, Math.max(1, score));
		} catch (Exception e) {
			int fallback = strictKnowledgeBaseOnly ? 5 : 6;
			log.warn("Failed to parse re-ranking score, defaulting to {}: {}", fallback, e.getMessage());
			return fallback;
		}
	}

	private String truncate(String text, int maxLength) {
		return text.length() <= maxLength ? text : text.substring(0, maxLength) + "...";
	}

}