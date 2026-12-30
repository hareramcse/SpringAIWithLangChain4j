package com.hs.conditionalworkflow.workflow.moderation;

import static org.bsc.langgraph4j.GraphDefinition.END;
import static org.bsc.langgraph4j.GraphDefinition.START;
import static org.bsc.langgraph4j.action.AsyncEdgeAction.edge_async;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.springframework.stereotype.Component;

import com.hs.conditionalworkflow.domain.ContentFlag;

@Component
public class ModerationGraphFactory {

	public static final String NODE_FORMAT = "format_post";
	public static final String NODE_ANALYZE = "analyze_content";
	public static final String NODE_APPROVE = "approve_post";
	public static final String NODE_FLAG = "flag_for_review";
	public static final String NODE_REJECT = "reject_post";

	private final BaseCheckpointSaver checkpointSaver;
	private final AtomicReference<CompiledGraph<ModerationState>> graph = new AtomicReference<>();

	public ModerationGraphFactory(BaseCheckpointSaver checkpointSaver) {
		this.checkpointSaver = checkpointSaver;
	}

	public CompiledGraph<ModerationState> graph() throws GraphStateException {
		CompiledGraph<ModerationState> cached = graph.get();
		if (cached != null) {
			return cached;
		}
		synchronized (this) {
			cached = graph.get();
			if (cached == null) {
				graph.set(cached = build().compile(CompileConfig.builder().checkpointSaver(checkpointSaver).build()));
			}
			return cached;
		}
	}

	private StateGraph<ModerationState> build() throws GraphStateException {
		return new StateGraph<>(ModerationState.SCHEMA, ModerationState::new)
				.addNode(NODE_FORMAT, node_async(this::formatPost))
				.addNode(NODE_ANALYZE, node_async(this::analyzeContent))
				.addNode(NODE_APPROVE, node_async(this::approvePost))
				.addNode(NODE_FLAG, node_async(this::flagForReview))
				.addNode(NODE_REJECT, node_async(this::rejectPost))
				.addEdge(START, NODE_FORMAT)
				.addEdge(NODE_FORMAT, NODE_ANALYZE)
				.addConditionalEdges(
						NODE_ANALYZE,
						edge_async(this::routeModeration),
						Map.of(NODE_APPROVE, NODE_APPROVE, NODE_FLAG, NODE_FLAG, NODE_REJECT, NODE_REJECT))
				.addEdge(NODE_APPROVE, END)
				.addEdge(NODE_FLAG, END)
				.addEdge(NODE_REJECT, END);
	}

	private Map<String, Object> formatPost(ModerationState state) {
		String formatted = "User (%s) says: %s".formatted(state.userReputation(), state.postContent());
		return Map.of(ModerationState.FORMATTED_POST, formatted);
	}

	private Map<String, Object> analyzeContent(ModerationState state) {
		String content = state.postContent().toLowerCase(Locale.ROOT);
		ContentFlag flag;
		if (content.contains("spam") || content.contains("buy now")) {
			flag = ContentFlag.REJECTED;
		} else if ("new_user".equalsIgnoreCase(state.userReputation())) {
			flag = ContentFlag.REVIEW;
		} else {
			flag = ContentFlag.APPROVED;
		}
		return Map.of(ModerationState.CONTENT_FLAG, flag.wireValue());
	}

	private Map<String, Object> approvePost(ModerationState state) {
		return Map.of(ModerationState.RESULT, "Post published successfully to the timeline.");
	}

	private Map<String, Object> flagForReview(ModerationState state) {
		return Map.of(ModerationState.RESULT, "Post sent to the human moderation queue.");
	}

	private Map<String, Object> rejectPost(ModerationState state) {
		return Map.of(ModerationState.RESULT, "Post automatically deleted due to policy violation.");
	}

	private String routeModeration(ModerationState state) {
		ContentFlag flag = state.contentFlag();
		if (flag == ContentFlag.APPROVED) {
			return NODE_APPROVE;
		}
		if (flag == ContentFlag.REVIEW) {
			return NODE_FLAG;
		}
		return NODE_REJECT;
	}
}