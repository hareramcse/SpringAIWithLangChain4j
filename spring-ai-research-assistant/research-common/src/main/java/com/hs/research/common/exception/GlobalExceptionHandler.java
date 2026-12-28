package com.hs.research.common.exception;

import java.io.IOException;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

import com.hs.research.common.dto.ErrorResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

/** Maps validation, guardrail, upload, and unexpected errors to {@link ErrorResponse}. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(AsyncRequestNotUsableException.class)
	public void asyncClientDisconnected(AsyncRequestNotUsableException ex) {
		log.debug("Async client disconnected: {}", ex.getMessage());
	}

	@ExceptionHandler(HttpMessageNotWritableException.class)
	public void messageNotWritable(HttpMessageNotWritableException ex) {
		if (ex.getMessage() != null && ex.getMessage().contains("text/event-stream")) {
			log.debug("Suppressed JSON error on event-stream: {}", ex.getMessage());
			return;
		}
		log.warn("HTTP response not writable: {}", ex.getMessage());
	}

	@ExceptionHandler(ResponseStatusException.class)
	public void handleResponseStatus(
			ResponseStatusException ex,
			WebRequest request,
			HttpServletRequest servletRequest,
			HttpServletResponse response) throws IOException {
		if (skipBodyForSseOrAsync(ex, servletRequest)) {
			return;
		}
		var status = ex.getStatusCode();
		int code = status.value();
		String message = ex.getReason() != null ? ex.getReason() : HttpStatus.valueOf(code).getReasonPhrase();
		if (code >= 500) {
			log.warn("HTTP {}: {}", code, message);
		}
		writeJson(response, HttpStatus.valueOf(code), message, request, HttpStatus.valueOf(code).getReasonPhrase());
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public void handleValidation(
			MethodArgumentNotValidException ex,
			WebRequest request,
			HttpServletRequest servletRequest,
			HttpServletResponse response) throws IOException {
		if (skipBodyForSseOrAsync(ex, servletRequest)) {
			return;
		}
		String message = ex.getBindingResult().getFieldErrors().stream()
				.map(e -> e.getField() + ": " + e.getDefaultMessage())
				.reduce((a, b) -> a + "; " + b)
				.orElse("Validation failed");
		writeJson(response, HttpStatus.BAD_REQUEST, message, request, "Validation Error");
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public void handleMaxUploadSize(
			MaxUploadSizeExceededException ex,
			WebRequest request,
			HttpServletRequest servletRequest,
			HttpServletResponse response) throws IOException {
		if (skipBodyForSseOrAsync(ex, servletRequest)) {
			return;
		}
		writeJson(response, HttpStatus.PAYLOAD_TOO_LARGE,
				"File size exceeds the maximum allowed limit of 20MB.",
				request, "File Too Large");
	}

	@ExceptionHandler(GuardrailBlockedException.class)
	public void handleGuardrailBlocked(
			GuardrailBlockedException ex,
			WebRequest request,
			HttpServletRequest servletRequest,
			HttpServletResponse response) throws IOException {
		if (skipBodyForSseOrAsync(ex, servletRequest)) {
			return;
		}
		writeJson(response, HttpStatus.BAD_REQUEST, ex.getMessage(), request, "Request Blocked");
	}

	@ExceptionHandler(WorkflowNotResumableException.class)
	public void handleWorkflowNotResumable(
			WorkflowNotResumableException ex,
			WebRequest request,
			HttpServletRequest servletRequest,
			HttpServletResponse response) throws IOException {
		if (skipBodyForSseOrAsync(ex, servletRequest)) {
			return;
		}
		writeJson(response, HttpStatus.CONFLICT, ex.getMessage(), request, "Workflow Not Resumable");
	}

	@ExceptionHandler(Exception.class)
	public void handleGeneral(
			Exception ex,
			WebRequest request,
			HttpServletRequest servletRequest,
			HttpServletResponse response) throws IOException {
		if (skipBodyForSseOrAsync(ex, servletRequest)) {
			return;
		}
		log.error("Unhandled exception", ex);
		writeJson(response, HttpStatus.INTERNAL_SERVER_ERROR,
				"An unexpected error occurred. Please try again later.",
				request, "Internal Server Error");
	}

	private boolean skipBodyForSseOrAsync(Exception ex, HttpServletRequest servletRequest) {
		if (ex instanceof AsyncRequestNotUsableException) {
			log.debug("Async client gone: {}", ex.getMessage());
			return true;
		}
		if (isRunEventsRequest(servletRequest)) {
			log.debug("Run SSE error (no JSON): {} — {}",
					servletRequest.getRequestURI(), ex.getMessage());
			return true;
		}
		return false;
	}

	private static boolean isRunEventsRequest(HttpServletRequest request) {
		if (request == null) {
			return false;
		}
		String uri = request.getRequestURI();
		return uri != null && uri.contains("/runs/") && uri.endsWith("/events");
	}

	private void writeJson(
			HttpServletResponse response,
			HttpStatus status,
			String message,
			WebRequest request,
			String errorTitle) throws IOException {
		if (response.isCommitted()) {
			return;
		}
		response.resetBuffer();
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		String json = "{\"status\":" + status.value()
				+ ",\"error\":\"" + jsonEscape(errorTitle) + "\""
				+ ",\"message\":\"" + jsonEscape(message) + "\""
				+ ",\"path\":\"" + jsonEscape(request.getDescription(false)) + "\""
				+ ",\"timestamp\":\"" + Instant.now() + "\"}";
		response.getWriter().write(json);
	}

	private static String jsonEscape(String text) {
		if (text == null) {
			return "";
		}
		return text.replace("\\", "\\\\")
				.replace("\"", "\\\"")
				.replace("\r", "\\r")
				.replace("\n", "\\n");
	}

}