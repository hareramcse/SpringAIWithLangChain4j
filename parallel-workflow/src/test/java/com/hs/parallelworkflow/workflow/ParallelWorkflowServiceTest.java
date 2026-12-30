package com.hs.parallelworkflow.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import com.hs.parallelworkflow.api.dto.EmployeeRunRequest;
import com.hs.parallelworkflow.api.dto.EssayRunRequest;

@SpringBootTest
@TestPropertySource(properties = { "app.llm.mock=true", "spring.profiles.active=" })
class ParallelWorkflowServiceTest {

	@Autowired
	ParallelWorkflowService workflowService;

	@Test
	void employeeParallelBranchesJoinInSummary() throws Exception {
		var result = workflowService.runEmployee(new EmployeeRunRequest("Bappy", 50000, 220, 7));
		assertThat(result.yearlySalary()).isEqualTo(600_000);
		assertThat(result.bonusAmount()).isEqualTo(100_000);
		assertThat(result.projectStatus()).isEqualTo("Excellent");
		assertThat(result.summary()).contains("Bappy").contains("Excellent");
	}

	@Test
	void essayParallelCriticsMergeScores() throws Exception {
		var result = workflowService.runEssay(new EssayRunRequest("Short sample essay about AI policy in Europe."));
		assertThat(result.individualScores()).hasSize(3);
		assertThat(result.avgScore()).isEqualTo(8.0);
		assertThat(result.overallFeedback()).isNotBlank();
		assertThat(result.languageFeedback()).contains("Mock language");
	}
}