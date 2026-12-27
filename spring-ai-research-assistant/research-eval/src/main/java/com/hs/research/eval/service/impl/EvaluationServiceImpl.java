package com.hs.research.eval.service.impl;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.hs.research.eval.dokimos.DokimosJudgeFactory;
import com.hs.research.eval.service.EvaluationService;

import dev.dokimos.core.EvalTestCase;
import dev.dokimos.core.EvalTestCaseParam;
import dev.dokimos.core.Evaluator;
import dev.dokimos.core.JudgeLM;
import dev.dokimos.core.evaluators.ContextualRelevanceEvaluator;
import dev.dokimos.core.evaluators.EvaluationException;
import dev.dokimos.core.evaluators.FaithfulnessEvaluator;
import dev.dokimos.core.evaluators.HallucinationEvaluator;
import dev.dokimos.core.evaluators.LLMJudgeEvaluator;
import dev.dokimos.langchain4j.LangChain4jSupport;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class EvaluationServiceImpl implements EvaluationService {

	private static final String RETRIEVAL_CONTEXT_KEY = "retrievalContext";
	private static final int MAX_JUDGE_CONTEXT_CHARS = 12_000;

	private final Evaluator faithfulnessEvaluator;
	private final Evaluator answerRelevanceEvaluator;
	private final Evaluator hallucinationEvaluator;
	private final Evaluator correctnessEvaluator;
	private final Evaluator contextualRelevanceEvaluator;
	private final Evaluator completenessEvaluator;

	public EvaluationServiceImpl(@Qualifier("fastModel") ChatModel judgeModel) {
		JudgeLM judge = DokimosJudgeFactory.from(judgeModel);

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

	@Override
	public EvalResult evaluate(String question, List<String> contextChunks, String generatedAnswer) {
		log.info("Running Dokimos evaluation for question: '{}'", question);

		List<String> contextForJudge = limitContextChunks(contextChunks);
		if (contextForJudge.isEmpty()) {
			log.warn("Skipping Dokimos eval — no retrieved context chunks");
			return new EvalResult(0, 0, 0, 0.0, "NO_CONTEXT");
		}

		String answer = generatedAnswer != null ? generatedAnswer.strip() : "";
		if (answer.isBlank()) {
			log.warn("Skipping Dokimos eval — no answer to score");
			return new EvalResult(0, 0, 0, 0.0, "NO_ANSWER");
		}

		EvalTestCase testCase = ragTestCase(question, contextForJudge, answer);

		double faithfulness = safeScore(faithfulnessEvaluator, testCase, 0.0, "faithfulness");
		double relevance = safeScore(answerRelevanceEvaluator, testCase, 0.0, "answer relevance");
		double hallucinationRate = safeScore(hallucinationEvaluator, testCase, 1.0, "hallucination");

		int faithfulness10 = scaleToTen(faithfulness);
		int relevance10 = scaleToTen(relevance);
		int hallucinationFree10 = scaleToTen(1.0 - clamp(hallucinationRate));

		double overall = (faithfulness10 + relevance10 + hallucinationFree10) / 3.0;
		String verdict = overall >= 7 ? "GOOD" : overall >= 5 ? "ACCEPTABLE" : "POOR";

		log.info("Dokimos evaluation complete: faithfulness={}, relevance={}, hallucinationFree={}, overall={}, verdict={}",
				faithfulness10, relevance10, hallucinationFree10, String.format("%.1f", overall), verdict);

		return new EvalResult(faithfulness10, relevance10, hallucinationFree10, overall, verdict);
	}

	@Override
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

	private static EvalTestCase ragTestCase(String question, List<String> contextChunks, String generatedAnswer) {
		return EvalTestCase.builder()
				.input(question)
				.actualOutput(LangChain4jSupport.OUTPUT_KEY, generatedAnswer)
				.actualOutput(LangChain4jSupport.CONTEXT_KEY, contextChunks)
				.build();
	}

	private static List<String> limitContextChunks(List<String> chunks) {
		if (chunks == null || chunks.isEmpty()) {
			return List.of();
		}
		List<String> limited = new ArrayList<>();
		int total = 0;
		for (String chunk : chunks) {
			if (chunk == null || chunk.isBlank()) {
				continue;
			}
			if (total >= MAX_JUDGE_CONTEXT_CHARS) {
				break;
			}
			int remaining = MAX_JUDGE_CONTEXT_CHARS - total;
			String piece = chunk.length() <= remaining ? chunk : chunk.substring(0, remaining);
			limited.add(piece);
			total += piece.length();
		}
		return limited;
	}

	private static double safeScore(Evaluator evaluator, EvalTestCase testCase, double fallback, String label) {
		try {
			return evaluator.evaluate(testCase).score();
		} catch (EvaluationException e) {
			log.warn("Dokimos {} evaluator failed (using fallback {}): {}", label, fallback, e.getMessage());
			return fallback;
		} catch (RuntimeException e) {
			log.warn("Dokimos {} evaluator error (using fallback {}): {}", label, fallback, e.getMessage());
			return fallback;
		}
	}

	private static List<String> segmentTexts(List<TextSegment> retrieved) {
		if (retrieved == null || retrieved.isEmpty()) {
			return List.of();
		}
		return retrieved.stream().map(TextSegment::text).toList();
	}

	private static int scaleToTen(double normalizedScore) {
		return Math.max(0, Math.min(10, (int) Math.round(clamp(normalizedScore) * 10)));
	}

	private static double clamp(double value) {
		return Math.max(0.0, Math.min(1.0, value));
	}
}