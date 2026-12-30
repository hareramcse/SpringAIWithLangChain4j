package com.hs.parallelworkflow.llm;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.hs.parallelworkflow.domain.CriterionEvaluation;

@Component
@ConditionalOnProperty(name = "app.llm.mock", havingValue = "true", matchIfMissing = true)
public class MockEssayLlmClient implements EssayLlmClient {

	@Override
	public CriterionEvaluation evaluateLanguage(String essay) {
		return new CriterionEvaluation(8, "Mock language: clear prose and varied sentence structure.");
	}

	@Override
	public CriterionEvaluation evaluateAnalysis(String essay) {
		return new CriterionEvaluation(7, "Mock analysis: good themes; could add more concrete examples.");
	}

	@Override
	public CriterionEvaluation evaluateClarity(String essay) {
		return new CriterionEvaluation(9, "Mock clarity: argument flows logically from section to section.");
	}

	@Override
	public String summarizeOverallFeedback(String languageFeedback, String analysisFeedback, String clarityFeedback) {
		return """
				Overall (mock): Strong clarity and language; analysis is solid but could be deeper.
				Language: %s
				Analysis: %s
				Clarity: %s
				""".formatted(languageFeedback, analysisFeedback, clarityFeedback).trim();
	}
}