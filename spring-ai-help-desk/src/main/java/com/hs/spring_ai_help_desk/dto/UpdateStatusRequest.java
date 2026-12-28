package com.hs.spring_ai_help_desk.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateStatusRequest(@NotBlank(message = "Status is required") String status) {
}