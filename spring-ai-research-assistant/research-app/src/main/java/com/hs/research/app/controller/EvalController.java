package com.hs.research.app.controller;

import java.util.List;
import java.util.Map;


import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hs.research.common.dto.EvalRequest;
import com.hs.research.common.dto.EvalResponse;
import com.hs.research.eval.service.ABTestService;
import com.hs.research.eval.service.EvaluationService;
import com.hs.research.eval.service.EvaluationService.EvalResult;
import com.hs.research.eval.evaluation.GoldDatasetLoader;
import com.hs.research.eval.evaluation.RegressionTestRunner;
import com.hs.research.rag.service.AdvancedRagService;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

/** RAG quality metrics, gold-dataset regression (RAG + fast model), and prompt/model A/B tests. */
@Slf4j
@RestController
@RequestMapping("/api/eval")
public class EvalController {

	private static final int MAX_PROMPT_CONTEXT_CHARS = 3_000;

	private final AdvancedRagService ragService;
	private final EvaluationService evaluationService;
	private final RegressionTestRunner regressionTestRunner;
	private final ABTestService abTestService;
	private final GoldDatasetLoader goldDatasetLoader;
	private final ChatModel fastModel;

	public EvalController(
			AdvancedRagService ragService,
			EvaluationService evaluationService,
			RegressionTestRunner regressionTestRunner,
			ABTestService abTestService,
			GoldDatasetLoader goldDatasetLoader,
			@Qualifier("fastModel") ChatModel fastModel) {
		this.ragService = ragService;
		this.evaluationService = evaluationService;
		this.regressionTestRunner = regressionTestRunner;
		this.abTestService = abTestService;
		this.goldDatasetLoader = goldDatasetLoader;
		this.fastModel = fastModel;
	}

	// ── Single evaluation ───────────────────────────────────────────────────────

	/** Scores a single question/answer pair for faithfulness, relevance, and hallucination. */
	@PostMapping("/run")
	public ResponseEntity<EvalResponse> runEvaluation(@Valid @RequestBody EvalRequest request) {
		log.info("Running evaluation for: '{}'", request.question());

		List<TextSegment> retrieved = ragService.retrieveWithoutCompression(request.question());
		String context = ragService.formatAsContext(retrieved);
		List<String> contextChunks = retrieved.stream().map(TextSegment::text).toList();

		String answer = request.answer() != null ? request.answer().strip() : "";
		if (answer.isBlank() && !contextChunks.isEmpty()) {
			String prompt = """
					Answer the question using ONLY the context below. Be concise.

					Context:
					%s

					Question: %s
					""".formatted(truncate(context, MAX_PROMPT_CONTEXT_CHARS), request.question());
			answer = fastModel.chat(prompt);
		}

		EvalResult evalResult = evaluationService.evaluate(request.question(), contextChunks, answer);

		EvalResponse response = new EvalResponse(
				request.question(), answer, context, retrieved.size(),
				evalResult.faithfulness(), evalResult.relevance(),
				evalResult.hallucinationFree(), evalResult.overallScore(), evalResult.verdict());

		return ResponseEntity.ok(response);
	}

	// ── Regression testing ──────────────────────────────────────────────────────

	/** Runs all gold dataset queries through the pipeline and detects quality regressions. */
	@PostMapping("/regression")
	public ResponseEntity<?> runRegressionTest(@RequestParam(required = false) String tag) {
		log.info("Running regression test suite (tag filter: {})", tag);
		RegressionTestRunner.RegressionReport report = regressionTestRunner.run(tag);
		return ResponseEntity.ok(report);
	}

	/**
	 * Get the last regression test run results.
	 */
	@GetMapping("/regression/last")
	public ResponseEntity<?> getLastRegressionRun() {
		RegressionTestRunner.RegressionReport lastRun = regressionTestRunner.getLastRun();
		if (lastRun == null) {
			return ResponseEntity.ok(Map.of("message", "No regression tests have been run yet"));
		}
		return ResponseEntity.ok(lastRun);
	}

	// ── A/B testing ─────────────────────────────────────────────────────────────

	/** Compares two prompt templates side-by-side on the gold dataset. */
	@PostMapping("/ab-test/prompts")
	public ResponseEntity<?> abTestPrompts(@RequestBody PromptABRequest request) {
		log.info("Running A/B test on prompts");
		ABTestService.ABTestReport report = abTestService.comparePrompts(
				request.promptA(), request.promptB(), request.tag());
		return ResponseEntity.ok(report);
	}

	/** Compares the powerful model (gpt-4o) vs the fast model (gpt-4o-mini) on gold dataset. */
	@PostMapping("/ab-test/models")
	public ResponseEntity<?> abTestModels(@RequestParam(required = false) String tag) {
		log.info("Running A/B test: powerful vs fast model");
		ABTestService.ABTestReport report = abTestService.compareModels(tag);
		return ResponseEntity.ok(report);
	}

	// ── Gold dataset inspection ──────────────────────────────────────────────────

	/** Lists all loaded gold dataset test cases, optionally filtered by tag. */
	@GetMapping("/gold-datasets")
	public ResponseEntity<?> listGoldDatasets(@RequestParam(required = false) String tag) {
		if (tag != null) {
			return ResponseEntity.ok(goldDatasetLoader.getByTag(tag));
		}
		return ResponseEntity.ok(goldDatasetLoader.getAll());
	}

	record PromptABRequest(String promptA, String promptB, String tag) {}

	private static String truncate(String text, int maxLen) {
		if (text == null) {
			return "";
		}
		return text.length() <= maxLen ? text : text.substring(0, maxLen) + "...";
	}
}
