package com.hs.iterativeworkflow.api.dto;

import java.util.List;

import com.hs.iterativeworkflow.domain.EvaluationOutcome;
import com.hs.iterativeworkflow.workflow.PostWorkflowState;

public record PostWorkflowResponse(
		String runId,
		String topic,
		String finalPost,
		EvaluationOutcome evaluation,
		String feedback,
		int iteration,
		int maxIteration,
		List<String> postHistory,
		List<String> feedbackHistory,
		List<EvaluationOutcome> evaluationHistory) {

	public static PostWorkflowResponse from(String runId, PostWorkflowState state) {
		return new PostWorkflowResponse(
				runId,
				state.topic(),
				state.post(),
				state.evaluation(),
				state.feedback(),
				state.iteration(),
				state.maxIteration(),
				state.postHistory(),
				state.feedbackHistory(),
				state.evaluationHistory());
	}
}