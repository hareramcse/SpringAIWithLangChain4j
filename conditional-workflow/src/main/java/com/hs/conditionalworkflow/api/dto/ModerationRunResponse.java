package com.hs.conditionalworkflow.api.dto;

public record ModerationRunResponse(
		String postContent,
		String userReputation,
		String formattedPost,
		String contentFlag,
		String result) {
}