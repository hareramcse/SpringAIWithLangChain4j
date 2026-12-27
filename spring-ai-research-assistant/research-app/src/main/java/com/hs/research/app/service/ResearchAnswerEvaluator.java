package com.hs.research.app.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.hs.research.common.dto.ResearchResponse.EvalScores;
import com.hs.research.eval.service.EvaluationService;
import com.hs.research.eval.service.EvaluationService.EvalResult;
import com.hs.research.rag.service.AdvancedRagService;

import dev.langchain4j.data.segment.TextSegment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResearchAnswerEvaluator {

	private final AdvancedRagService ragService;
	private final EvaluationService evaluationService;

	public EvalScores score(String question, String answer) {
		if (question == null || question.isBlank() || answer == null || answer.isBlank()) {
			return null;
		}
		List<TextSegment> retrieved = ragService.retrieveWithoutCompression(question);
		List<String> chunks = retrieved.stream().map(TextSegment::text).toList();
		EvalResult result = evaluationService.evaluate(question, chunks, answer);
		if ("NO_CONTEXT".equals(result.verdict()) || "NO_ANSWER".equals(result.verdict())) {
			log.info("Skipping eval scores in response: {}", result.verdict());
			return null;
		}
		return new EvalScores(
				result.faithfulness(),
				result.relevance(),
				result.hallucinationFree(),
				result.overallScore(),
				result.verdict());
	}
}