package com.hs.research.common.dto;

public record ResearchRunStatus(
		String runId,
		String phase,
		String phaseLabel,
		boolean complete,
		ResearchResponse result,
		String error) {}