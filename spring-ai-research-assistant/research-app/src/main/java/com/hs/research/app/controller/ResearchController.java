package com.hs.research.app.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.hs.research.agents.service.DocumentIngestionService;
import com.hs.research.app.service.ResearchExecutionService;
import com.hs.research.common.dto.ResearchRequest;
import com.hs.research.common.dto.ResearchResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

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

	private static String resolveQuestion(String question, String filename) {
		if (question != null && question.trim().length() >= 5) {
			return question.trim();
		}
		return DEFAULT_DOCUMENT_QUESTION + " Document: \"" + filename + "\".";
	}
}