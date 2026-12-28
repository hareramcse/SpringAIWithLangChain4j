package com.hs.spring_ai_help_desk.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record IngestTextRequest(
		@NotBlank(message = "Source name is required") String sourceName,
		@NotBlank(message = "Content cannot be empty") @Size(max = 50000, message = "Content must not exceed 50000 characters") String content) {
}