package com.hs.research.app.config;

import java.io.IOException;
import java.time.Instant;
import java.util.Set;


import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hs.research.common.dto.ErrorResponse;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * When {@code app.security.api-key} is set, requires {@code X-API-Key} on all {@code /api/**} routes.
 * SSE ({@code EventSource}) may pass the same key as query param {@code apiKey}.
 */
@Component
@Order(1)
@RequiredArgsConstructor
@ConditionalOnExpression("!'${app.security.api-key:}'.isBlank()")
public class AdminApiKeyFilter implements Filter {

	private static final Set<String> ACTUATOR_PUBLIC = Set.of(
			"/actuator/health",
			"/actuator/info");

	@Value("${app.security.api-key}")
	private String apiKey;

	private final ObjectMapper objectMapper;

	@Override
	public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
			throws IOException, ServletException {
		HttpServletRequest req = (HttpServletRequest) request;
		String path = req.getRequestURI();

		if (isProtected(path) && !authorized(req)) {
			writeUnauthorized((HttpServletResponse) response);
			return;
		}
		chain.doFilter(request, response);
	}

	private boolean isProtected(String path) {
		if (ACTUATOR_PUBLIC.contains(path)) {
			return false;
		}
		return path.startsWith("/api/");
	}

	private boolean authorized(HttpServletRequest req) {
		if (matchesApiKey(req.getHeader("X-API-Key"))) {
			return true;
		}
		return matchesApiKey(req.getParameter("apiKey"));
	}

	private boolean matchesApiKey(String candidate) {
		return StringUtils.hasText(apiKey) && apiKey.equals(candidate);
	}

	private void writeUnauthorized(HttpServletResponse res) throws IOException {
		res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		res.setContentType(MediaType.APPLICATION_JSON_VALUE);
		objectMapper.writeValue(res.getWriter(), new ErrorResponse(
				401, "Unauthorized", "Valid X-API-Key header required.",
				null, Instant.now()));
	}
}