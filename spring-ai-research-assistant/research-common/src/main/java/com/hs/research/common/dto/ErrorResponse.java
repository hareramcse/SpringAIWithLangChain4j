package com.hs.research.common.dto;

import java.time.Instant;

/** Standardized error response returned by the {@link com.hs.research.common.exception.GlobalExceptionHandler}. */
public record ErrorResponse(
		int status,
		String error,
		String message,
		String path,
		Instant timestamp
) {}
