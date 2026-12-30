package com.hs.iterativeworkflow.workflow;

import java.util.HashMap;
import java.util.UUID;

import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.GraphResult;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.RunnableConfig;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.hs.iterativeworkflow.api.dto.PostRunRequest;
import com.hs.iterativeworkflow.api.dto.PostWorkflowResponse;

@Service
public class PostWorkflowService {

	private final PostWorkflowGraphFactory graphFactory;

	public PostWorkflowService(PostWorkflowGraphFactory graphFactory) {
		this.graphFactory = graphFactory;
	}

	public PostWorkflowResponse run(PostRunRequest request) {
		if (request == null || !StringUtils.hasText(request.topic())) {
			throw new IllegalArgumentException("topic is required");
		}
		int maxIteration = request.maxIteration() > 0 ? request.maxIteration() : 5;
		String runId = UUID.randomUUID().toString();
		var init = new HashMap<String, Object>();
		init.put(PostWorkflowState.TOPIC, request.topic().trim());
		init.put(PostWorkflowState.ITERATION, 1);
		init.put(PostWorkflowState.MAX_ITERATION, maxIteration);
		return invoke(GraphInput.args(init), runId);
	}

	private PostWorkflowResponse invoke(GraphInput input, String runId) {
		try {
			CompiledGraph<PostWorkflowState> graph = graphFactory.compiledGraph();
			RunnableConfig config = RunnableConfig.builder().threadId(runId).build();
			GraphResult result = graph.invokeSync(input, config);
			PostWorkflowState state = result.asState();
			if (state == null) {
				throw new IllegalStateException("Workflow returned empty state");
			}
			return PostWorkflowResponse.from(runId, state);
		} catch (GraphStateException e) {
			throw new IllegalStateException("Post workflow graph error: " + e.getMessage(), e);
		}
	}
}