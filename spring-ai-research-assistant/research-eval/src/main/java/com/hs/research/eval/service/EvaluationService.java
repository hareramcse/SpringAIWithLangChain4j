package com.hs.research.eval.service;

import java.util.List;

import dev.langchain4j.data.segment.TextSegment;

public interface EvaluationService {

	/**
	 * @param contextChunks retrieved KB chunk texts (Dokimos faithfulness expects a list under {@code context})
	 */
	EvalResult evaluate(String question, List<String> contextChunks, String generatedAnswer);

	GoldMetricsResult computeGoldMetrics(
			String question,
			String generatedAnswer,
			String expectedAnswer,
			List<TextSegment> retrieved);

	record EvalResult(
			int faithfulness,
			int relevance,
			int hallucinationFree,
			double overallScore,
			String verdict) {}

	record GoldMetricsResult(
			double correctness,
			double retrievalPrecision,
			double retrievalRecall,
			int completeness,
			double compositeScore) {}
}