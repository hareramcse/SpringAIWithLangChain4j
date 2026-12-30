package com.hs.conditionalworkflow.workflow;

import java.util.Map;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.stereotype.Service;

import com.hs.conditionalworkflow.api.dto.ModerationRunRequest;
import com.hs.conditionalworkflow.api.dto.ModerationRunResponse;
import com.hs.conditionalworkflow.workflow.moderation.ModerationGraphFactory;
import com.hs.conditionalworkflow.workflow.moderation.ModerationState;

@Service
public class ConditionalWorkflowService {

	private final GraphInvoker invoker;
	private final ModerationGraphFactory moderationGraphFactory;

	public ConditionalWorkflowService(GraphInvoker invoker, ModerationGraphFactory moderationGraphFactory) {
		this.invoker = invoker;
		this.moderationGraphFactory = moderationGraphFactory;
	}

	public ModerationRunResponse runModeration(ModerationRunRequest request) throws GraphStateException {
		ModerationState state = invoker.invoke(
				moderationGraphFactory.graph(),
				Map.of(
						ModerationState.POST_CONTENT, request.postContent(),
						ModerationState.USER_REPUTATION, request.userReputation()));
		var flag = state.contentFlag();
		return new ModerationRunResponse(
				request.postContent(),
				request.userReputation(),
				state.formattedPost(),
				flag != null ? flag.wireValue() : null,
				state.result());
	}
}