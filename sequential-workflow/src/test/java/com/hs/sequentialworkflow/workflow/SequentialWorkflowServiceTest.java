package com.hs.sequentialworkflow.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import com.hs.sequentialworkflow.api.dto.BlogRunRequest;

@SpringBootTest
@TestPropertySource(properties = { "app.llm.mock=true", "spring.profiles.active=" })
class SequentialWorkflowServiceTest {

	@Autowired
	SequentialWorkflowService workflowService;

	@Test
	void blogChainingReturnsOutlineAndContent() throws Exception {
		var result = workflowService.runBlog(new BlogRunRequest("Agentic AI"));
		assertThat(result.title()).isEqualTo("Agentic AI");
		assertThat(result.outline()).contains("Introduction");
		assertThat(result.content()).contains("Agentic AI");
		assertThat(result.steps()).hasSize(2);
		assertThat(result.steps().get(1).graphNode()).isEqualTo("create_blog");
	}
}