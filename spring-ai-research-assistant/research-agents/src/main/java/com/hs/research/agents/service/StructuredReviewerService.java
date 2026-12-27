package com.hs.research.agents.service;

import com.hs.research.common.dto.StructuredReview;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;
import dev.langchain4j.service.spring.AiServiceWiringMode;

@AiService(wiringMode = AiServiceWiringMode.EXPLICIT, chatModel = "powerfulModel")
public interface StructuredReviewerService {

	@SystemMessage("""
			You are a Senior Research Reviewer. Evaluate the report against these criteria (1-10 scale):
			- faithfulness: Is every claim grounded in the sources?
			- relevance: Does the report answer the question?
			- completeness: Are all available sources utilized?
			- clarity: Is the report well-structured and clear?
			- hallucinationFree: Does the report avoid fabricated information?

			Verdict rules:
			- PASS: overallScore >= 7.0 and no individual score below 5
			- NEEDS_REVISION: overallScore >= 5.0 or any score between 3-5
			- FAIL: overallScore < 5.0 or any score below 3
			""")
	@UserMessage("""
			Review this research report:

			Original Question: {{question}}

			Research Findings (Sources): {{findings}}

			Report: {{report}}
			""")
	StructuredReview review(String question, String findings, String report);
}