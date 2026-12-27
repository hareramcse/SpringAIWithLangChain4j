package com.hs.research.app.controller;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lightweight flags for the operator console (no auth required). */
@RestController
@RequestMapping("/api/app")
public class AppUiHintsController {

	@Value("${app.hitl.force-pause:false}")
	private boolean forceHitlPause;

	@GetMapping("/ui-hints")
	public ResponseEntity<Map<String, Object>> uiHints() {
		return ResponseEntity.ok(Map.of(
				"forceHitlPause", forceHitlPause));
	}
}