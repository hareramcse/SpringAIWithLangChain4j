package com.hs.research.app.service;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.hs.research.agents.graph.GraphThreadIds;
import com.hs.research.agents.graph.PipelineGraphStateReader;
import com.hs.research.agents.graph.ResearchPipelineState;
import com.hs.research.agents.service.ConversationalResearchService;
import com.hs.research.common.dto.PipelineChatContext;
import com.hs.research.workflow.workflow.WorkflowExecution;
import com.hs.research.workflow.workflow.WorkflowState;
import com.hs.research.workflow.workflow.WorkflowStateMachine;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class WorkflowGraphChatService {

	private final WorkflowStateMachine stateMachine;
	private final PipelineGraphStateReader graphStateReader;
	private final ConversationalResearchService conversationalResearchService;

	public String chat(long workflowId, String sessionId, String message) {
		WorkflowExecution execution = stateMachine.getExecution(workflowId);
		if (execution == null) {
			throw new IllegalArgumentException("Workflow not found: " + workflowId);
		}
		if (execution.getCurrentState() == WorkflowState.CREATED) {
			throw new IllegalStateException("Workflow has not started yet — run the pipeline first");
		}
		String effectiveSession = StringUtils.hasText(sessionId)
				? sessionId
				: "workflow-" + workflowId;

		PipelineChatContext context = graphStateReader
				.load(GraphThreadIds.workflow(workflowId))
				.map(this::toContext)
				.orElseGet(() -> fallbackContext(execution));

		return conversationalResearchService.chatWithPipelineContext(effectiveSession, message, context);
	}

	private PipelineChatContext toContext(ResearchPipelineState state) {
		String status = state.status();
		if (status == null || status.isBlank()) {
			status = "IN_PROGRESS";
		}
		return new PipelineChatContext(
				state.question(),
				status,
				state.researchBrief(),
				state.report(),
				state.reviewJson(),
				state.kbContext());
	}

	private PipelineChatContext fallbackContext(WorkflowExecution execution) {
		return new PipelineChatContext(
				execution.getQuestion(),
				execution.getFinalStatus() != null ? execution.getFinalStatus() : execution.getCurrentState().name(),
				null,
				execution.getCheckpointData(),
				null,
				null);
	}
}