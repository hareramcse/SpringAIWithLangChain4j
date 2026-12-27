package com.hs.research.common.exception;

import java.time.Instant;


import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import com.hs.research.common.dto.ErrorResponse;

import lombok.extern.slf4j.Slf4j;

/** Maps validation, guardrail, upload, and unexpected errors to {@link ErrorResponse}. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ErrorResponse> handleValidation(
			MethodArgumentNotValidException ex, WebRequest request) {
		String message = ex.getBindingResult().getFieldErrors().stream()
				.map(e -> e.getField() + ": " + e.getDefaultMessage())
				.reduce((a, b) -> a + "; " + b)
				.orElse("Validation failed");

		return ResponseEntity.badRequest().body(new ErrorResponse(
				400, "Validation Error", message,
				request.getDescription(false), Instant.now()));
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ErrorResponse> handleMaxUploadSize(
			MaxUploadSizeExceededException ex, WebRequest request) {
		return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).body(new ErrorResponse(
				413, "File Too Large", "File size exceeds the maximum allowed limit of 20MB.",
				request.getDescription(false), Instant.now()));
	}

	@ExceptionHandler(GuardrailBlockedException.class)
	public ResponseEntity<ErrorResponse> handleGuardrailBlocked(
			GuardrailBlockedException ex, WebRequest request) {
		return ResponseEntity.badRequest().body(new ErrorResponse(
				400, "Request Blocked", ex.getMessage(),
				request.getDescription(false), Instant.now()));
	}

	@ExceptionHandler(WorkflowNotResumableException.class)
	public ResponseEntity<ErrorResponse> handleWorkflowNotResumable(
			WorkflowNotResumableException ex, WebRequest request) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(
				409, "Workflow Not Resumable", ex.getMessage(),
				request.getDescription(false), Instant.now()));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleGeneral(
			Exception ex, WebRequest request) {
		log.error("Unhandled exception", ex);
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(
				500, "Internal Server Error",
				"An unexpected error occurred. Please try again later.",
				request.getDescription(false), Instant.now()));
	}
}
