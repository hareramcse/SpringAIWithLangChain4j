package com.hs.iterativeworkflow.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import com.hs.iterativeworkflow.api.dto.PostRunRequest;
import com.hs.iterativeworkflow.domain.EvaluationOutcome;

@SpringBootTest
@TestPropertySource(properties = { "app.llm.mock=true", "spring.profiles.active=" })
class PostWorkflowServiceTest {

	@Autowired
	PostWorkflowService workflowService;

	@Test
	void iterativeLoopApprovesAfterOptimize() {
		var result = workflowService.run(new PostRunRequest("agentic AI", 5));
		assertThat(result.evaluation()).isEqualTo(EvaluationOutcome.APPROVED);
		assertThat(result.postHistory()).hasSizeGreaterThanOrEqualTo(2);
		assertThat(result.feedbackHistory()).hasSize(2);
		assertThat(result.evaluationHistory()).containsExactly(
				EvaluationOutcome.NEEDS_IMPROVEMENT,
				EvaluationOutcome.APPROVED);
		assertThat(result.finalPost()).contains("rev 2");
	}
}