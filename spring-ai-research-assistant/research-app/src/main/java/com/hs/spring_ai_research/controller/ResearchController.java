package com.hs.spring_ai_research.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.hs.spring_ai_research.agent.OrchestratorService;
import com.hs.spring_ai_research.agent.OrchestratorService.OrchestratorResult;
import com.hs.spring_ai_research.dto.ResearchRequest;
import com.hs.spring_ai_research.dto.ResearchResponse;
import com.hs.spring_ai_research.guardrails.GuardrailChain;
import com.hs.spring_ai_research.guardrails.GuardrailChain.InputGuardrailResult;
import com.hs.spring_ai_research.service.DocumentIngestionService;
import com.hs.spring_ai_research.application.ResearchExecutionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Primary research API: guardrails → cache → LangGraph4j pipeline → optional SSE stream.
 *
 * <p>Flow: {@link #research(ResearchRequest)} → {@link ResearchExecutionService} →
 * {@link OrchestratorService} → graph nodes in {@code ResearchPipelineGraphFactory}.
 * Response fields: {@code researchBrief} (researcher), {@code report} (writer), {@code review} (reviewer).</p>
 */
@Tag(name = "Research", description = "Multi-agent LangGraph pipeline (Researcher → Writer → Reviewer)")
@Slf4j
@RestController
@RequestMapping("/api/research")
@RequiredArgsConstructor
public class ResearchController {

	private static final String DEFAULT_DOCUMENT_QUESTION = """
			Analyze the uploaded document and produce a structured research report. \
			Cover main themes, important facts and claims, gaps or limitations, and suggested follow-up questions.\
			""";

	private final ResearchExecutionService researchExecutionService;
	private final DocumentIngestionService documentIngestionService;
	private final GuardrailChain guardrailChain;
	private final OrchestratorService orchestratorService;

	@Operation(summary = "Run full research pipeline")
	@PostMapping
	public ResponseEntity<ResearchResponse> research(@Valid @RequestBody ResearchRequest request) {
		log.info("Research request received: '{}'", request.question());
		ResearchResponse body = researchExecutionService.execute(
				request.question(), request.skipCache(), null, null);
		return ResponseEntity.ok(body);
	}

	@Operation(summary = "Ingest file then run pipeline")
	@PostMapping(value = "/with-document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<?> researchWithDocument(
			@RequestParam("file") MultipartFile file,
			@RequestParam(value = "question", required = false) String question,
			@RequestParam(value = "category", defaultValue = "upload") String category,
			@RequestParam(value = "skipCache", defaultValue = "true") boolean skipCache) {
		if (file == null || file.isEmpty()) {
			return ResponseEntity.badRequest().body(
					new ResearchResponse("BLOCKED", null, null, null, "A non-empty file is required.", null, null));
		}

		String filename = StringUtils.cleanPath(file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload");
		log.info("Research with document: file={}, size={}, category={}", filename, file.getSize(), category);

		int chunks;
		try {
			chunks = documentIngestionService.ingestFile(file, category);
		} catch (RuntimeException e) {
			log.error("Ingestion failed for {}", filename, e);
			return ResponseEntity.badRequest().body(
					new ResearchResponse("BLOCKED", null, null, null,
							"Failed to ingest file: " + e.getMessage(), null, null));
		}

		String effectiveQuestion = resolveQuestion(question, filename);
		ResearchResponse body = researchExecutionService.execute(
				effectiveQuestion, skipCache, filename, chunks);
		return ResponseEntity.ok(body);
	}

	@Operation(summary = "Stream pipeline results (SSE)")
	@GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter streamResearch(@RequestParam String question) {
		SseEmitter emitter = new SseEmitter(300_000L);

		Thread.startVirtualThread(() -> {
			try {
				emitter.send(SseEmitter.event()
						.name("status").data("Starting research pipeline..."));

				InputGuardrailResult guardrailResult = guardrailChain.processInput(question);
				if (guardrailResult.blocked()) {
					emitter.send(SseEmitter.event()
							.name("error").data("Blocked: " + guardrailResult.blockReason().reason()));
					emitter.complete();
					return;
				}

				emitter.send(SseEmitter.event()
						.name("status").data("Guardrails passed. Searching knowledge base..."));

				String safeQuestion = guardrailResult.processedInput();
				OrchestratorResult result = orchestratorService.execute(safeQuestion);

				emitter.send(SseEmitter.event()
						.name("status").data("Research complete. Generating report..."));

				if (result.researchBrief() != null) {
					emitter.send(SseEmitter.event()
							.name("research").data(result.researchBrief()));
				}

				if (result.report() != null) {
					emitter.send(SseEmitter.event()
							.name("report").data(result.report()));
				}

				if (result.review() != null) {
					emitter.send(SseEmitter.event()
							.name("review").data(result.review()));
				}

				emitter.send(SseEmitter.event()
						.name("done").data(result.status()));
				emitter.complete();

			} catch (Exception e) {
				log.error("SSE streaming error", e);
				emitter.completeWithError(e);
			}
		});

		return emitter;
	}

	private static String resolveQuestion(String question, String filename) {
		if (question != null && question.trim().length() >= 5) {
			return question.trim();
		}
		return DEFAULT_DOCUMENT_QUESTION + " Document: \"" + filename + "\".";
	}
}