package com.hs.spring_ai_help_desk.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
		@NotBlank(message = "Conversation ID is required") String conversationId,
		@NotBlank(message = "Message cannot be empty") @Size(max = 5000, message = "Message must not exceed 5000 characters") String message) {
}