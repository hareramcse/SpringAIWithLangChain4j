package com.hs.research.eval.evaluation;

import java.util.List;

/**
 * Represents a single gold-standard test case for evaluation.
 */
public record GoldDataset(
		String query,
		String expectedAnswer,
		String context,
		List<String> tags
) {}