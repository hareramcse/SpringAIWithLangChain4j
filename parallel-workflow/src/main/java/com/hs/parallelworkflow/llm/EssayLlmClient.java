package com.hs.parallelworkflow.llm;

import com.hs.parallelworkflow.domain.CriterionEvaluation;

public interface EssayLlmClient {

	CriterionEvaluation evaluateLanguage(String essay);

	CriterionEvaluation evaluateAnalysis(String essay);

	CriterionEvaluation evaluateClarity(String essay);

	String summarizeOverallFeedback(String languageFeedback, String analysisFeedback, String clarityFeedback);
}