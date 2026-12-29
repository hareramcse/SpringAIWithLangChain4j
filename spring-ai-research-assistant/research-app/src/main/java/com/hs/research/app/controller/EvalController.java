package com.hs.research.app.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hs.research.app.service.EvalGoldenQuestionsLoader;
import com.hs.research.common.dto.EvalGoldenSuite;
import com.hs.research.common.dto.EvalRequest;
import com.hs.research.common.dto.EvalResponse;
import com.hs.research.eval.service.EvaluationService;
import com.hs.research.eval.service.EvaluationService.EvalResult;
import com.hs.research.rag.service.AdvancedRagService;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

/** Single-question RAG quality scoring (Dokimos). */
@Slf4j
@RestController
@RequestMapping("/api/eval")
public class EvalController {

	private static final int MAX_PROMPT_CONTEXT_CHARS = 3_000;

	private final AdvancedRagService ragService;
	private final EvaluationService evaluationService;
	private final EvalGoldenQuestionsLoader goldenQuestionsLoader;
	private final ChatModel fastModel;

	public EvalController(
			AdvancedRagService ragService,
			EvaluationService evaluationService,
			EvalGoldenQuestionsLoader goldenQuestionsLoader,
			@Qualifier("fastModel") ChatModel fastModel) {
		this.ragService = ragService;
		this.evaluationService = evaluationService;
		this.goldenQuestionsLoader = goldenQuestionsLoader;
		this.fastModel = fastModel;
	}

	/** Golden regression questions (ingest {@code knowledgeBaseFixture} first). */
	@GetMapping("/golden-questions")
	public ResponseEntity<EvalGoldenSuite> goldenQuestions() {
		return ResponseEntity.ok(goldenQuestionsLoader.load());
	}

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

		return ResponseEntity.ok(new EvalResponse(
				request.question(), answer, context, retrieved.size(),
				evalResult.faithfulness(), evalResult.relevance(),
				evalResult.hallucinationFree(), evalResult.overallScore(), evalResult.verdict()));
	}

	private static String truncate(String text, int maxLen) {
		if (text == null) {
			return "";
		}
		return text.length() <= maxLen ? text : text.substring(0, maxLen) + "...";
	}
}