package com.hs.research.eval.service;

import java.time.Instant;
import java.util.List;

public interface ABTestService {

	ABTestReport comparePrompts(String promptTemplateA, String promptTemplateB, String tag);

	ABTestReport compareModels(String tag);

	record ABTestCaseResult(
			String query,
			String answerA, double scoreA, String verdictA,
			String answerB, double scoreB, String verdictB,
			String winner
	) {}

	record ABTestReport(
			String testType, Instant timestamp, int totalCases,
			double averageScoreA, double averageScoreB, String winner,
			List<ABTestCaseResult> results
	) {}
}