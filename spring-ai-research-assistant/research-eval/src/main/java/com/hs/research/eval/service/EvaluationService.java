package com.hs.research.eval.service;

import java.util.List;

public interface EvaluationService {

	EvalResult evaluate(String question, List<String> contextChunks, String generatedAnswer);

	record EvalResult(
			int faithfulness,
			int relevance,
			int hallucinationFree,
			double overallScore,
			String verdict) {}
}