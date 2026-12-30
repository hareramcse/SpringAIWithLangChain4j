package com.hs.conditionalworkflow.workflow;

import java.util.Map;
import java.util.UUID;

import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.stereotype.Component;

@Component
public class GraphInvoker {

	public <S extends AgentState> S invoke(CompiledGraph<S> graph, Map<String, Object> init) {
		var config = RunnableConfig.builder().threadId(UUID.randomUUID().toString()).build();
		var result = graph.invokeSync(GraphInput.args(init), config);
		S state = result.asState();
		if (state == null) {
			throw new IllegalStateException("Graph returned empty state");
		}
		return state;
	}
}