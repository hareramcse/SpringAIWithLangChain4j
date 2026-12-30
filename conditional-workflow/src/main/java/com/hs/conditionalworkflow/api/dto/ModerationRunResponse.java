package com.hs.conditionalworkflow.api.dto;

import java.util.List;

public record ModerationRunResponse(
		String postContent,
		String userReputation,
		String formattedPost,
		String contentFlag,
		String result,
		String routedNode,
		List<ModerationWorkflowStep> steps) {
}