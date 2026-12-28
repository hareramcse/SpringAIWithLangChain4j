package com.hs.spring_ai_help_desk.dto;

import java.time.Instant;

public record ChatResponse(String conversationId, String message, Instant timestamp) {

	public static ChatResponse of(String conversationId, String message) {
		return new ChatResponse(conversationId, message, Instant.now());
	}

}