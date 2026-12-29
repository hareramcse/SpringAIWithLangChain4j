package com.hs.travel_agent.config;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Browsers request {@code /favicon.ico} by default; without a handler Spring may throw
 * {@link org.springframework.web.servlet.resource.NoResourceFoundException}.
 */
@RestController
public class FaviconController {

	@GetMapping("/favicon.ico")
	public ResponseEntity<Void> favicon() {
		return ResponseEntity.notFound().build();
	}
}