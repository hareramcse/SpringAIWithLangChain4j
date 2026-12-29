package com.hs.research.app.service;

import java.io.IOException;
import java.io.InputStream;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hs.research.common.dto.EvalGoldenSuite;

@Component
public class EvalGoldenQuestionsLoader {

	private static final String RESOURCE = "fixtures/eval-golden-questions.json";

	private final ObjectMapper objectMapper;
	private volatile EvalGoldenSuite cached;

	public EvalGoldenQuestionsLoader(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	public EvalGoldenSuite load() {
		EvalGoldenSuite suite = cached;
		if (suite != null) {
			return suite;
		}
		synchronized (this) {
			if (cached == null) {
				cached = readSuite();
			}
			return cached;
		}
	}

	private EvalGoldenSuite readSuite() {
		try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
			return objectMapper.readValue(in, EvalGoldenSuite.class);
		} catch (IOException e) {
			throw new IllegalStateException("Failed to load " + RESOURCE, e);
		}
	}
}