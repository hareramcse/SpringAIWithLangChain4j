package com.hs.research.app.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

class EvalGoldenQuestionsLoaderTest {

	@Test
	void loadsGoldenQuestionsFromClasspath() {
		var loader = new EvalGoldenQuestionsLoader(new ObjectMapper());
		var suite = loader.load();
		assertThat(suite.knowledgeBaseFixture()).contains("aurora-research-platform-kb.txt");
		assertThat(suite.questions()).isNotEmpty();
		assertThat(suite.questions().getFirst().id()).isNotBlank();
		assertThat(suite.questions().getFirst().question()).isNotBlank();
	}
}