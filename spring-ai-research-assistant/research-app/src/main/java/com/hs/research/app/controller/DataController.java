package com.hs.research.app.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hs.research.rag.service.IndexHealthService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Index health check used by the operator console. */
@Slf4j
@RestController
@RequestMapping("/api/data")
@RequiredArgsConstructor
public class DataController {

	private final IndexHealthService indexHealthService;

	@GetMapping("/index-health")
	public ResponseEntity<?> getIndexHealth(
			@RequestParam(defaultValue = "text-embedding-3-small") String currentModel) {
		return ResponseEntity.ok(indexHealthService.getIndexHealth(currentModel));
	}
}