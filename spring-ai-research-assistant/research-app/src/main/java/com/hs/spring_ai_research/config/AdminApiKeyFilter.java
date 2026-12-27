package com.hs.spring_ai_research.config;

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
import com.hs.spring_ai_research.dto.ErrorResponse;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/** Guards sensitive routes when {@code app.security.api-key} is configured. */
@Component
@Order(1)
@RequiredArgsConstructor
@ConditionalOnExpression("!'${app.security.api-key:}'.isBlank()")
public class AdminApiKeyFilter implements Filter {

	private static final Set<String> PROTECTED_PREFIXES = Set.of(
			"/api/admin", "/api/dx", "/api/security");

	@Value("${app.security.api-key}")
	private String apiKey;

	private final ObjectMapper objectMapper;

	@Override
	public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
			throws IOException, ServletException {
		HttpServletRequest req = (HttpServletRequest) request;
		String path = req.getRequestURI();

		if (isProtected(path) && !matchesApiKey(req.getHeader("X-API-Key"))) {
			writeUnauthorized((HttpServletResponse) response);
			return;
		}
		chain.doFilter(request, response);
	}

	private boolean isProtected(String path) {
		return PROTECTED_PREFIXES.stream().anyMatch(path::startsWith);
	}

	private boolean matchesApiKey(String header) {
		return StringUtils.hasText(apiKey) && apiKey.equals(header);
	}

	private void writeUnauthorized(HttpServletResponse res) throws IOException {
		res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		res.setContentType(MediaType.APPLICATION_JSON_VALUE);
		objectMapper.writeValue(res.getWriter(), new ErrorResponse(
				401, "Unauthorized", "Valid X-API-Key header required.",
				null, Instant.now()));
	}
}