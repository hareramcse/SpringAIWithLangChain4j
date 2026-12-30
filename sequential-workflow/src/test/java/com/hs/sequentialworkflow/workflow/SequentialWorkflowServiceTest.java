package com.hs.sequentialworkflow.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = { "app.llm.mock=true", "spring.profiles.active=" })
class SequentialWorkflowServiceTest {

	@Autowired
	SequentialWorkflowService workflowService;

	@Test
	void temperatureChainLabelsMild() throws Exception {
		var result = workflowService.runTemperature(25);
		assertThat(result.tempFahrenheit()).isEqualTo(77.0);
		assertThat(result.weatherStatus()).isEqualTo("Hot");
	}

	@Test
	void qaReturnsMockAnswer() throws Exception {
		var result = workflowService.runQa("Who created Python?");
		assertThat(result.answer()).contains("Guido");
	}

	@Test
	void blogChainingReturnsOutlineAndContent() throws Exception {
		var result = workflowService.runBlog("Agentic AI");
		assertThat(result.outline()).contains("Introduction");
		assertThat(result.content()).contains("Agentic AI");
	}
}