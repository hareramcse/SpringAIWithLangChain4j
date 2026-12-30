package com.hs.parallelworkflow.api.dto;

/**
 * One row in the UI timeline (parallel critics or join node).
 */
public record EssayWorkflowStep(
		int step,
		String phase,
		String graphNode,
		String title,
		Integer score,
		String detail) {
}