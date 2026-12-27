package com.hs.research.agents.graph;

import java.util.Optional;

import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.state.StateSnapshot;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Reads the latest {@link ResearchPipelineState} from a LangGraph checkpoint thread. */
@Slf4j
@Component
@RequiredArgsConstructor
public class PipelineGraphStateReader {

	private final ResearchPipelineGraphFactory graphFactory;

	public Optional<ResearchPipelineState> load(String graphThreadId) {
		if (graphThreadId == null || graphThreadId.isBlank()) {
			return Optional.empty();
		}
		try {
			CompiledGraph<ResearchPipelineState> graph = graphFactory.compiledGraph();
			RunnableConfig config = RunnableConfig.builder().threadId(graphThreadId).build();
			Optional<StateSnapshot<ResearchPipelineState>> snapshot = graph.stateOf(config);
			if (snapshot.isEmpty()) {
				return Optional.empty();
			}
			ResearchPipelineState state = snapshot.get().state();
			return state != null ? Optional.of(state) : Optional.empty();
		} catch (GraphStateException e) {
			log.warn("Could not read graph state for thread {}: {}", graphThreadId, e.getMessage());
			return Optional.empty();
		}
	}
}