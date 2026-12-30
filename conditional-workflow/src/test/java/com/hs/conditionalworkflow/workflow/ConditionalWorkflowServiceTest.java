package com.hs.conditionalworkflow.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.hs.conditionalworkflow.api.dto.ModerationRunRequest;

@SpringBootTest
class ConditionalWorkflowServiceTest {

	@Autowired
	ConditionalWorkflowService workflowService;

	@Test
	void moderationRoutesNewUserToReviewQueue() throws Exception {
		var result = workflowService.runModeration(
				new ModerationRunRequest("Check out this amazing new product!", "new_user"));
		assertThat(result.contentFlag()).isEqualTo("review");
		assertThat(result.result()).contains("moderation queue");
	}

	@Test
	void moderationRejectsSpamKeywords() throws Exception {
		var result = workflowService.runModeration(new ModerationRunRequest("spam buy now cheap", "trusted"));
		assertThat(result.contentFlag()).isEqualTo("rejected");
		assertThat(result.result()).contains("deleted");
	}

	@Test
	void moderationApprovesTrustedUserWithCleanPost() throws Exception {
		var result = workflowService.runModeration(
				new ModerationRunRequest("Thoughts on engineering culture", "trusted"));
		assertThat(result.contentFlag()).isEqualTo("approved");
		assertThat(result.result()).contains("published");
	}
}