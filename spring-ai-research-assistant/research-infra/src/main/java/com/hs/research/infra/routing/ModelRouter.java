package com.hs.research.infra.routing;

import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/** Scores query complexity for metadata (actual routing uses configured agent models). */
@Slf4j
@Service
public class ModelRouter {

	private final double complexityThreshold;

	private static final Set<String> COMPLEXITY_KEYWORDS = Set.of(
			"compare", "analyze", "evaluate", "explain why", "trade-offs",
			"advantages and disadvantages", "in-depth", "comprehensive",
			"architecture", "design", "strategy", "how does", "what are the implications",
			"critically", "assessment", "multi-step", "relationship between"
	);

	public ModelRouter(@Value("${app.models.complexity-threshold}") double complexityThreshold) {
		this.complexityThreshold = complexityThreshold;
	}

	public String getRoutedModelName(String query) {
		double score = scoreComplexity(query);
		return score >= complexityThreshold ? "gpt-4o" : "gpt-4o-mini";
	}

	public double scoreComplexity(String query) {
		String lower = query.toLowerCase();
		double score = 0.0;

		if (query.length() > 200) score += 0.3;
		else if (query.length() > 100) score += 0.2;
		else if (query.length() > 50) score += 0.1;

		long keywordMatches = COMPLEXITY_KEYWORDS.stream()
				.filter(lower::contains)
				.count();
		score += Math.min(keywordMatches * 0.15, 0.45);

		long questionMarks = query.chars().filter(c -> c == '?').count();
		if (questionMarks > 1) score += 0.2;

		long separators = query.chars().filter(c -> c == ',' || c == ';').count();
		if (separators > 3) score += 0.1;

		return Math.min(score, 1.0);
	}
}