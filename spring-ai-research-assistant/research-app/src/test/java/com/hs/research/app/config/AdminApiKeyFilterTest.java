package com.hs.research.app.config;

import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;

@ExtendWith(MockitoExtension.class)
class AdminApiKeyFilterTest {

	@Mock
	private FilterChain chain;

	private AdminApiKeyFilter filter;

	@BeforeEach
	void setUp() {
		filter = new AdminApiKeyFilter(new ObjectMapper().findAndRegisterModules());
		ReflectionTestUtils.setField(filter, "apiKey", "secret-key");
	}

	@Test
	void allowsPublicActuatorHealth() throws Exception {
		var req = new MockHttpServletRequest("GET", "/actuator/health");
		var res = new MockHttpServletResponse();
		filter.doFilter(req, res, chain);
		verify(chain).doFilter(req, res);
	}

	@Test
	void allowsApiWithHeaderKey() throws Exception {
		var req = new MockHttpServletRequest("GET", "/api/admin/costs");
		req.addHeader("X-API-Key", "secret-key");
		var res = new MockHttpServletResponse();
		filter.doFilter(req, res, chain);
		verify(chain).doFilter(req, res);
	}

	@Test
	void allowsSseWithQueryApiKey() throws Exception {
		var req = new MockHttpServletRequest("GET", "/api/research/runs/abc/events");
		req.setQueryString("apiKey=secret-key");
		req.addParameter("apiKey", "secret-key");
		var res = new MockHttpServletResponse();
		filter.doFilter(req, res, chain);
		verify(chain).doFilter(req, res);
	}
}