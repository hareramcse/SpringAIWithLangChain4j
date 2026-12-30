package com.hs.parallelworkflow.api.dto;

import java.util.List;

public record EssayRunResponse(
		String essay,
		String languageFeedback,
		String analysisFeedback,
		String clarityFeedback,
		String overallFeedback,
		List<Integer> individualScores,
		Double avgScore,
		Integer languageScore,
		Integer analysisScore,
		Integer clarityScore,
		List<EssayWorkflowStep> steps) {
}