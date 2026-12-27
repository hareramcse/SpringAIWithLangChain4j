package com.hs.research.app.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hs.research.infra.service.SemanticCacheService;
import com.hs.research.infra.service.SemanticCacheService.CacheStats;
import com.hs.research.common.observability.CostTracker;
import com.hs.research.common.observability.CostTracker.CostSummary;
import com.hs.research.common.observability.TraceInterceptor;

import lombok.RequiredArgsConstructor;

/** Costs, semantic cache stats, and LLM traces for the operator console. */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

	private final CostTracker costTracker;
	private final SemanticCacheService cacheService;
	private final TraceInterceptor traceInterceptor;

	@GetMapping("/costs")
	public ResponseEntity<CostSummary> getCosts() {
		return ResponseEntity.ok(costTracker.getSummary());
	}

	@GetMapping("/cache/stats")
	public ResponseEntity<CacheStats> getCacheStats() {
		return ResponseEntity.ok(cacheService.getStats());
	}

	@GetMapping("/traces")
	public ResponseEntity<?> getTraces(@RequestParam(defaultValue = "20") int limit) {
		return ResponseEntity.ok(traceInterceptor.getRecentTraces(limit));
	}
}