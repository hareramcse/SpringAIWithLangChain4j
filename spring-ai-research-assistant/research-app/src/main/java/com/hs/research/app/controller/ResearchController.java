package com.hs.research.app.controller;

import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.hs.research.agents.graph.GraphThreadIds;
import com.hs.research.agents.service.DocumentIngestionService;
import com.hs.research.agents.support.PipelineLog;
import com.hs.research.app.service.ResearchExecutionService;
import com.hs.research.app.service.ResearchRunRegistry;
import com.hs.research.app.stream.ResearchRunStreamHub;
import com.hs.research.common.dto.ResearchRequest;
import com.hs.research.common.dto.ResearchRunOptions;
import com.hs.research.common.dto.ResearchResponse;
import com.hs.research.common.dto.ResearchRunAccepted;
import com.hs.research.common.dto.ResearchRunStatus;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

@Tag(name = "Research", description = "Multi-agent LangGraph pipeline (Researcher → Writer → Reviewer)")
@Slf4j
@RestController
@RequestMapping("/api/research")
public class ResearchController {

	private static final String DEFAULT_DOCUMENT_QUESTION = """
			Analyze the uploaded document and produce a structured research report. \
			Cover main themes, important facts and claims, gaps or limitations, and suggested follow-up questions.\
			""";

	private final ResearchExecutionService researchExecutionService;
	private final DocumentIngestionService documentIngestionService;
	private final ResearchRunRegistry runRegistry;
	private final ResearchRunStreamHub runStreamHub;
	private final Executor researchRunExecutor;

	public ResearchController(
			ResearchExecutionService researchExecutionService,
			DocumentIngestionService documentIngestionService,
			ResearchRunRegistry runRegistry,
			ResearchRunStreamHub runStreamHub,
			@Qualifier("researchRunExecutor") Executor researchRunExecutor) {
		this.researchExecutionService = researchExecutionService;
		this.documentIngestionService = documentIngestionService;
		this.runRegistry = runRegistry;
		this.runStreamHub = runStreamHub;
		this.researchRunExecutor = researchRunExecutor;
	}

	@Operation(summary = "Run full research pipeline (synchronous)")
	@PostMapping
	public ResponseEntity<ResearchResponse> research(@Valid @RequestBody ResearchRequest request) {
		log.info("research sync question='{}'", PipelineLog.clip(request.question(), 100));
		ResearchResponse body = researchExecutionService.execute(
				ResearchRunOptions.of(request.question(), request.skipCache()));
		return ResponseEntity.ok(body);
	}

	@Operation(summary = "Start research pipeline (poll /runs/{runId} for live agent phase)")
	@PostMapping("/runs")
	public ResponseEntity<ResearchRunAccepted> startResearchRun(@Valid @RequestBody ResearchRequest request) {
		String runId = runRegistry.create();
		log.info("{}queued question='{}'", PipelineLog.prefix(runId), PipelineLog.clip(request.question(), 100));
		researchRunExecutor.execute(() -> {
			try {
				String graphThread = GraphThreadIds.researchRun(runId);
				ResearchResponse response = researchExecutionService.execute(
						ResearchRunOptions.withGraph(
								request.question(), request.skipCache(), runId, graphThread, false));
				if ("AWAITING_APPROVAL".equals(response.status())) {
					runRegistry.completeAwaitingApproval(runId, response);
				} else {
					runRegistry.complete(runId, response);
				}
			} catch (Exception e) {
				log.error("{}failed: {}", PipelineLog.prefix(runId), e.getMessage(), e);
				runRegistry.fail(runId, e.getMessage() != null ? e.getMessage() : "Research failed");
			}
		});
		return ResponseEntity.accepted().body(new ResearchRunAccepted(runId));
	}

	@Operation(summary = "Poll research run status and result")
	@GetMapping("/runs/{runId}")
	public ResponseEntity<ResearchRunStatus> getResearchRun(@PathVariable String runId) {
		return runRegistry.get(runId)
				.map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.notFound().build());
	}

	@Operation(summary = "SSE stream of phase and LangGraph node events for an async run")
	@GetMapping(value = "/runs/{runId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public org.springframework.web.servlet.mvc.method.annotation.SseEmitter streamResearchRun(
			@PathVariable String runId) {
		if (runRegistry.get(runId).isEmpty()) {
			return runStreamHub.rejectUnknownRun(runId);
		}
		return runStreamHub.subscribe(runId);
	}

	@Operation(summary = "Ingest file then run pipeline")
	@PostMapping(value = "/with-document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<ResearchResponse> researchWithDocument(
			@RequestParam("file") MultipartFile file,
			@RequestParam(value = "question", required = false) String question,
			@RequestParam(value = "category", defaultValue = "upload") String category,
			@RequestParam(value = "skipCache", defaultValue = "true") boolean skipCache) {
		if (file == null || file.isEmpty()) {
			return ResponseEntity.badRequest().body(
					new ResearchResponse("BLOCKED", null, null, null, "A non-empty file is required.", null, null, null));
		}

		String filename = StringUtils.cleanPath(file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload");
		log.info("Research with document: file={}, size={}, category={}", filename, file.getSize(), category);

		int chunks;
		try {
			chunks = documentIngestionService.ingestFile(file, category).chunksInKnowledgeBase();
		} catch (RuntimeException e) {
			log.error("Ingestion failed for {}", filename, e);
			return ResponseEntity.badRequest().body(
					new ResearchResponse("BLOCKED", null, null, null,
							"Failed to ingest file: " + e.getMessage(), null, null, null));
		}

		String effectiveQuestion = resolveQuestion(question, filename);
		ResearchResponse body = researchExecutionService.execute(
				ResearchRunOptions.withUpload(effectiveQuestion, skipCache, filename, chunks));
		return ResponseEntity.ok(body);
	}

	private static String resolveQuestion(String question, String filename) {
		if (question != null && question.trim().length() >= 5) {
			return question.trim();
		}
		return DEFAULT_DOCUMENT_QUESTION + " Document: \"" + filename + "\".";
	}
}