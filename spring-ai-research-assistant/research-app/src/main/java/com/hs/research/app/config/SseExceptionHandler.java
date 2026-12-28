package com.hs.research.app.config;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

import lombok.extern.slf4j.Slf4j;

/**
 * SSE/async requests use {@code text/event-stream}; the global JSON {@code ErrorResponse} handler
 * cannot write on those connections (client disconnect → secondary errors).
 */
@Slf4j
@ControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SseExceptionHandler {

	@ExceptionHandler(AsyncRequestNotUsableException.class)
	public void clientDisconnected(AsyncRequestNotUsableException ex) {
		log.debug("SSE client disconnected: {}", ex.getMessage());
	}

	@ExceptionHandler(HttpMessageNotWritableException.class)
	public void notWritableOnEventStream(HttpMessageNotWritableException ex) {
		if (ex.getMessage() != null && ex.getMessage().contains("text/event-stream")) {
			log.debug("Suppressed JSON error on event-stream response: {}", ex.getMessage());
			return;
		}
		log.warn("HTTP response not writable: {}", ex.getMessage());
	}
}