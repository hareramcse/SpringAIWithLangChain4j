package com.hs.research.app.controller;

import java.util.Map;


import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.hs.research.common.dto.IngestTextRequest;
import com.hs.research.agents.service.DocumentIngestionService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Upload files or raw text into the vector knowledge base (used by the operator console). */
@Slf4j
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {

	private final DocumentIngestionService ingestionService;

	/** Uploads a file (PDF, DOCX, TXT) and ingests it into the vector store. */
	@PostMapping("/upload")
	public ResponseEntity<?> uploadDocument(
			@RequestParam("file") MultipartFile file,
			@RequestParam(value = "category", defaultValue = "general") String category) {
		log.info("Document upload: name={}, size={}, category={}", 
				file.getOriginalFilename(), file.getSize(), category);

		var result = ingestionService.ingestFile(file, category);

		String attempted = file.getOriginalFilename();
		String indexedSource = result.duplicate() ? result.source() : attempted;

		return ResponseEntity.ok(Map.of(
				"message", result.duplicate()
						? "Document already in knowledge base (same content)"
						: "Document ingested successfully",
				"filename", attempted,
				"attemptedFilename", attempted,
				"indexedSource", indexedSource,
				"duplicate", result.duplicate(),
				"existingSource", indexedSource,
				"ingestedThisUpload", !result.duplicate(),
				"chunksCreated", result.chunksCreated(),
				"chunksInKnowledgeBase", result.chunksInKnowledgeBase(),
				"category", category));
	}

	/**
	 * Ingest raw text with metadata directly into the knowledge base.
	 */
	@PostMapping("/ingest-text")
	public ResponseEntity<?> ingestText(@Valid @RequestBody IngestTextRequest request) {
		log.info("Text ingestion: source={}, category={}", request.source(), request.category());

		var result = ingestionService.ingestText(request.text(), request.source(), request.category());

		return ResponseEntity.ok(Map.of(
				"message", result.duplicate()
						? "Text already in knowledge base (same content)"
						: "Text ingested successfully",
				"source", request.source(),
				"duplicate", result.duplicate(),
				"existingSource", result.source(),
				"chunksCreated", result.chunksCreated(),
				"chunksInKnowledgeBase", result.chunksInKnowledgeBase(),
				"category", request.category()));
	}
}
