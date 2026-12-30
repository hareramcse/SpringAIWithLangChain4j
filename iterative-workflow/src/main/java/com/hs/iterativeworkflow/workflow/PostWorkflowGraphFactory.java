package com.hs.iterativeworkflow.workflow;

import static org.bsc.langgraph4j.GraphDefinition.END;
import static org.bsc.langgraph4j.GraphDefinition.START;
import static org.bsc.langgraph4j.action.AsyncEdgeAction.edge_async;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

import java.util.HashMap;
import java.util.Map;

import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.springframework.stereotype.Component;

import com.hs.iterativeworkflow.domain.EvaluationOutcome;
import com.hs.iterativeworkflow.llm.PostLlmClient;

/**
 * Python notebook parity: generate → evaluate → (optimize → evaluate)* until approved or max iterations.
 */
@Component
public class PostWorkflowGraphFactory {

	public static final String NODE_GENERATE = "generate";
	public static final String NODE_EVALUATE = "evaluate";
	public static final String NODE_OPTIMIZE = "optimize";

	private final PostLlmClient llm;
	private final BaseCheckpointSaver checkpointSaver;
	private volatile CompiledGraph<PostWorkflowState> compiledGraph;

	public PostWorkflowGraphFactory(PostLlmClient llm, BaseCheckpointSaver checkpointSaver) {
		this.llm = llm;
		this.checkpointSaver = checkpointSaver;
	}

	public CompiledGraph<PostWorkflowState> compiledGraph() throws GraphStateException {
		CompiledGraph<PostWorkflowState> graph = compiledGraph;
		if (graph == null) {
			synchronized (this) {
				graph = compiledGraph;
				if (graph == null) {
					compiledGraph = graph = buildGraph()
							.compile(CompileConfig.builder().checkpointSaver(checkpointSaver).build());
				}
			}
		}
		return graph;
	}

	private StateGraph<PostWorkflowState> buildGraph() throws GraphStateException {
		return new StateGraph<>(PostWorkflowState.SCHEMA, PostWorkflowState::new)
				.addNode(NODE_GENERATE, node_async(this::generate))
				.addNode(NODE_EVALUATE, node_async(this::evaluate))
				.addNode(NODE_OPTIMIZE, node_async(this::optimize))
				.addEdge(START, NODE_GENERATE)
				.addEdge(NODE_GENERATE, NODE_EVALUATE)
				.addConditionalEdges(
						NODE_EVALUATE,
						edge_async(this::routeEvaluation),
						Map.of("approved", END, "needs_improvement", NODE_OPTIMIZE))
				.addEdge(NODE_OPTIMIZE, NODE_EVALUATE);
	}

	private Map<String, Object> generate(PostWorkflowState state) {
		String post = llm.generatePost(state.topic());
		var m = new HashMap<String, Object>();
		m.put(PostWorkflowState.POST, post);
		m.put(PostWorkflowState.POST_HISTORY, java.util.List.of(post));
		return m;
	}

	private Map<String, Object> evaluate(PostWorkflowState state) {
		var result = llm.evaluatePost(state.post());
		var m = new HashMap<String, Object>();
		m.put(PostWorkflowState.EVALUATION, result.evaluation());
		m.put(PostWorkflowState.FEEDBACK, result.feedback());
		m.put(PostWorkflowState.FEEDBACK_HISTORY, java.util.List.of(result.feedback()));
		m.put(PostWorkflowState.EVALUATION_HISTORY, java.util.List.of(result.evaluation()));
		return m;
	}

	private Map<String, Object> optimize(PostWorkflowState state) {
		String improved = llm.optimizePost(state.topic(), state.post(), state.feedback());
		var m = new HashMap<String, Object>();
		m.put(PostWorkflowState.POST, improved);
		m.put(PostWorkflowState.POST_HISTORY, java.util.List.of(improved));
		m.put(PostWorkflowState.ITERATION, state.iteration() + 1);
		return m;
	}

	/**
	 * Stop at END when iteration cap is hit, or when the critic approves after at least one
	 * revision (when {@code maxIteration > 1}). Otherwise loop through optimize → evaluate.
	 */
	private String routeEvaluation(PostWorkflowState state) {
		if (state.iteration() >= state.maxIteration()) {
			return "approved";
		}
		if (state.evaluation() == EvaluationOutcome.APPROVED && minRevisionsSatisfied(state)) {
			return "approved";
		}
		return "needs_improvement";
	}

	private static boolean minRevisionsSatisfied(PostWorkflowState state) {
		if (state.maxIteration() <= 1) {
			return true;
		}
		return state.postHistory().size() >= 2;
	}
}