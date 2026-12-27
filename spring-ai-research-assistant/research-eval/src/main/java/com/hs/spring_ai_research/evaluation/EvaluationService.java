package com.hs.spring_ai_research.evaluation;

import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import dev.dokimos.core.EvalTestCase;
import dev.dokimos.core.EvalTestCaseParam;
import dev.dokimos.core.Evaluator;
import dev.dokimos.core.JudgeLM;
import dev.dokimos.core.evaluators.ContextualRelevanceEvaluator;
import dev.dokimos.core.evaluators.FaithfulnessEvaluator;
import dev.dokimos.core.evaluators.HallucinationEvaluator;
import dev.dokimos.core.evaluators.LLMJudgeEvaluator;
import dev.dokimos.langchain4j.LangChain4jSupport;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;

/** RAG quality scoring via <a href="https://dokimos.dev/">Dokimos</a> evaluators and a LangChain4j judge model. */
@Slf4j
@Service
public class EvaluationService {

	private static final String RETRIEVAL_CONTEXT_KEY = "retrievalContext";

	private final Evaluator faithfulnessEvaluator;
	private final Evaluator answerRelevanceEvaluator;
	private final Evaluator hallucinationEvaluator;
	private final Evaluator correctnessEvaluator;
	private final Evaluator contextualRelevanceEvaluator;
	private final Evaluator completenessEvaluator;

	public EvaluationService(@Qualifier("powerfulModel") ChatModel powerfulModel) {
		JudgeLM judge = LangChain4jSupport.asJudge(powerfulModel);

		this.faithfulnessEvaluator = FaithfulnessEvaluator.builder()
				.name("Faithfulness")
				.judge(judge)
				.contextKey(LangChain4jSupport.CONTEXT_KEY)
				.threshold(0.0)
				.build();

		this.answerRelevanceEvaluator = LLMJudgeEvaluator.builder()
				.name("Answer relevance")
				.judge(judge)
				.criteria("""
						Does the actual output directly and completely address the user's input question?
						Score highly when on-topic and substantive; score low when off-topic or evasive.""")
				.evaluationParams(List.of(EvalTestCaseParam.INPUT, EvalTestCaseParam.ACTUAL_OUTPUT))
				.threshold(0.0)
				.build();

		this.hallucinationEvaluator = HallucinationEvaluator.builder()
				.name("Hallucination rate")
				.judge(judge)
				.contextKey(LangChain4jSupport.CONTEXT_KEY)
				.threshold(1.0)
				.build();

		this.correctnessEvaluator = LLMJudgeEvaluator.builder()
				.name("Correctness")
				.judge(judge)
				.criteria("Is the actual output factually aligned with the expected reference answer?")
				.evaluationParams(List.of(
						EvalTestCaseParam.INPUT,
						EvalTestCaseParam.EXPECTED_OUTPUT,
						EvalTestCaseParam.ACTUAL_OUTPUT))
				.threshold(0.0)
				.build();

		this.contextualRelevanceEvaluator = ContextualRelevanceEvaluator.builder()
				.name("Retrieval relevance")
				.judge(judge)
				.retrievalContextKey(RETRIEVAL_CONTEXT_KEY)
				.threshold(0.0)
				.build();

		this.completenessEvaluator = LLMJudgeEvaluator.builder()
				.name("Completeness")
				.judge(judge)
				.criteria("""
						Compare the actual output to the expected reference answer.
						Does the actual output cover the key points from the expected answer?""")
				.evaluationParams(List.of(EvalTestCaseParam.EXPECTED_OUTPUT, EvalTestCaseParam.ACTUAL_OUTPUT))
				.threshold(0.0)
				.build();
	}

	public EvalResult evaluate(String question, String retrievedContext, String generatedAnswer) {
		log.info("Running Dokimos evaluation for question: '{}'", question);

		EvalTestCase testCase = ragTestCase(question, retrievedContext, generatedAnswer);

		double faithfulness = faithfulnessEvaluator.evaluate(testCase).score();
		double relevance = answerRelevanceEvaluator.evaluate(testCase).score();
		double hallucinationRate = hallucinationEvaluator.evaluate(testCase).score();

		int faithfulness10 = scaleToTen(faithfulness);
		int relevance10 = scaleToTen(relevance);
		int hallucinationFree10 = scaleToTen(1.0 - clamp(hallucinationRate));

		double overall = (faithfulness10 + relevance10 + hallucinationFree10) / 3.0;
		String verdict = overall >= 7 ? "GOOD" : overall >= 5 ? "ACCEPTABLE" : "POOR";

		log.info("Dokimos evaluation complete: faithfulness={}, relevance={}, hallucinationFree={}, overall={}, verdict={}",
				faithfulness10, relevance10, hallucinationFree10, String.format("%.1f", overall), verdict);

		return new EvalResult(faithfulness10, relevance10, hallucinationFree10, overall, verdict);
	}

	public GoldMetricsResult computeGoldMetrics(
			String question,
			String generatedAnswer,
			String expectedAnswer,
			List<TextSegment> retrieved) {
		double retrievalRelevance = contextualRelevanceEvaluator.evaluate(
				EvalTestCase.builder()
						.input(question)
						.actualOutput(RETRIEVAL_CONTEXT_KEY, segmentTexts(retrieved))
						.build()).score();

		EvalTestCase goldCase = EvalTestCase.builder()
				.input(question)
				.actualOutput(generatedAnswer)
				.expectedOutput(expectedAnswer)
				.build();

		double correctness = correctnessEvaluator.evaluate(goldCase).score();
		double completeness = completenessEvaluator.evaluate(goldCase).score();

		double composite = (correctness * 0.3) + (retrievalRelevance * 0.4) + (completeness * 0.3);
		return new GoldMetricsResult(
				correctness,
				retrievalRelevance,
				retrievalRelevance,
				scaleToTen(completeness),
				composite);
	}

	private static EvalTestCase ragTestCase(String question, String retrievedContext, String generatedAnswer) {
		return EvalTestCase.builder()
				.input(question)
				.actualOutput(LangChain4jSupport.OUTPUT_KEY, generatedAnswer)
				.actualOutput(LangChain4jSupport.CONTEXT_KEY, retrievedContext)
				.build();
	}

	private static List<String> segmentTexts(List<TextSegment> retrieved) {
		if (retrieved == null || retrieved.isEmpty()) {
			return List.of();
		}
		return retrieved.stream().map(TextSegment::text).toList();
	}

	private static int scaleToTen(double normalizedScore) {
		return Math.max(1, Math.min(10, (int) Math.round(clamp(normalizedScore) * 10)));
	}

	private static double clamp(double value) {
		return Math.max(0.0, Math.min(1.0, value));
	}

	public record EvalResult(
			int faithfulness,
			int relevance,
			int hallucinationFree,
			double overallScore,
			String verdict) {}

	public record GoldMetricsResult(
			double correctness,
			double retrievalPrecision,
			double retrievalRecall,
			int completeness,
			double compositeScore) {}
}