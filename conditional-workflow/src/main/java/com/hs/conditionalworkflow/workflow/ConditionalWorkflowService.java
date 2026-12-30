package com.hs.conditionalworkflow.workflow;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.stereotype.Service;

import com.hs.conditionalworkflow.api.dto.ModerationRunRequest;
import com.hs.conditionalworkflow.api.dto.ModerationRunResponse;
import com.hs.conditionalworkflow.api.dto.ModerationWorkflowStep;
import com.hs.conditionalworkflow.domain.ContentFlag;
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
		ContentFlag flag = state.contentFlag();
		String flagWire = flag != null ? flag.wireValue() : null;
		String routedNode = routeNode(flag);
		return new ModerationRunResponse(
				request.postContent(),
				request.userReputation(),
				state.formattedPost(),
				flagWire,
				state.result(),
				routedNode,
				buildSteps(request, state, flagWire, routedNode));
	}

	private static String routeNode(ContentFlag flag) {
		if (flag == ContentFlag.APPROVED) {
			return ModerationGraphFactory.NODE_APPROVE;
		}
		if (flag == ContentFlag.REVIEW) {
			return ModerationGraphFactory.NODE_FLAG;
		}
		return ModerationGraphFactory.NODE_REJECT;
	}

	private static List<ModerationWorkflowStep> buildSteps(
			ModerationRunRequest request,
			ModerationState state,
			String flagWire,
			String routedNode) {
		var steps = new ArrayList<ModerationWorkflowStep>();
		steps.add(new ModerationWorkflowStep(
				1,
				"prepare",
				ModerationGraphFactory.NODE_FORMAT,
				"Format post",
				state.formattedPost() != null ? state.formattedPost() : ""));
		steps.add(new ModerationWorkflowStep(
				2,
				"classify",
				ModerationGraphFactory.NODE_ANALYZE,
				"Analyze content",
				classificationDetail(request, flagWire)));
		String branchTitle = switch (routedNode) {
			case ModerationGraphFactory.NODE_APPROVE -> "Approve and publish";
			case ModerationGraphFactory.NODE_FLAG -> "Flag for human review";
			default -> "Reject post";
		};
		steps.add(new ModerationWorkflowStep(
				3,
				"route",
				routedNode,
				branchTitle,
				"Router chose this branch because content_flag = " + flagWire + ".\n\n" + (state.result() != null ? state.result() : "")));
		return List.copyOf(steps);
	}

	private static String classificationDetail(ModerationRunRequest request, String flagWire) {
		String content = request.postContent().toLowerCase(Locale.ROOT);
		String reason;
		if (content.contains("spam") || content.contains("buy now")) {
			reason = "Matched blocked phrases (spam / buy now) → rejected.";
		} else if ("new_user".equalsIgnoreCase(request.userReputation())) {
			reason = "No spam signals, but user_reputation is new_user → review queue.";
		} else {
			reason = "No spam signals and trusted reputation → approved.";
		}
		return reason + "\n\ncontent_flag set to: " + flagWire;
	}
}