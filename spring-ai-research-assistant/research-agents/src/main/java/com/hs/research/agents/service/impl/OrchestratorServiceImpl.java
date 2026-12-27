package com.hs.research.agents.service.impl;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.state.StateSnapshot;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.hs.research.agents.graph.ResearchPipelineGraphFactory;
import com.hs.research.agents.graph.ResearchPipelineState;
import com.hs.research.agents.service.OrchestratorService;
import com.hs.research.common.observability.CostTracker;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrchestratorServiceImpl implements OrchestratorService {

	private final CostTracker costTracker;
	private final ResearchPipelineGraphFactory graphFactory;

	@Override
	public OrchestratorResult execute(String question) {
		return execute(question, null, null, false);
	}

	@Override
	public OrchestratorResult execute(String question, String runId, String graphThreadId, boolean resumeGraph) {
		String traceId = costTracker.startTrace("research-pipeline");
		long startTime = System.currentTimeMillis();
		boolean resumed = false;

		log.info("=== LangGraph4j Orchestrator START: '{}' ===", question);

		try {
			CompiledGraph<ResearchPipelineState> graph = graphFactory.compiledGraph();
			RunnableConfig config = runnableConfig(graphThreadId);
			GraphInput input = GraphInput.args(newRunInputs(question, runId, startTime));

			if (resumeGraph && StringUtils.hasText(graphThreadId)) {
				Optional<StateSnapshot<ResearchPipelineState>> snapshot = graph.stateOf(config);
				if (snapshot.isPresent() && hasPendingWork(snapshot.get())) {
					resumed = true;
					input = resumeInput(runId);
					log.info("Resuming LangGraph thread {} (next nodes: {})",
							graphThreadId, snapshot.get().next());
				} else {
					log.info("No pending LangGraph checkpoint for thread {} — starting pipeline from scratch",
							graphThreadId);
				}
			}

			ResearchPipelineState finalState = graph
					.invoke(input, config)
					.orElseThrow(() -> new IllegalStateException("LangGraph returned empty state"));

			long duration = System.currentTimeMillis() - startTime;
			log.info(
					"=== LangGraph4j Orchestrator END: resumed={}, status={}, agents={}, revisions={}, duration={}ms ===",
					resumed, finalState.status(), finalState.totalAgentCalls(), finalState.revisionCycles(), duration);

			return toOrchestratorResult(finalState, duration);
		} catch (GraphStateException e) {
			throw new IllegalStateException("Failed to compile research pipeline graph", e);
		} finally {
			costTracker.endTrace(traceId);
		}
	}

	private static boolean hasPendingWork(StateSnapshot<ResearchPipelineState> snapshot) {
		return snapshot != null && snapshot.next() != null && !snapshot.next().isEmpty();
	}

	private static RunnableConfig runnableConfig(String graphThreadId) {
		if (!StringUtils.hasText(graphThreadId)) {
			return RunnableConfig.empty();
		}
		return RunnableConfig.builder().threadId(graphThreadId).build();
	}

	private static GraphInput resumeInput(String runId) {
		if (runId != null && !runId.isBlank()) {
			return GraphInput.resume(Map.of(ResearchPipelineState.RUN_ID, runId));
		}
		return GraphInput.resume();
	}

	private static Map<String, Object> newRunInputs(String question, String runId, long startTime) {
		Map<String, Object> inputs = new HashMap<>();
		inputs.put(ResearchPipelineState.QUESTION, question);
		inputs.put(ResearchPipelineState.REVISION_CYCLES, 0);
		inputs.put(ResearchPipelineState.TOTAL_AGENT_CALLS, 0);
		inputs.put(ResearchPipelineState.STARTED_AT_MS, startTime);
		if (runId != null && !runId.isBlank()) {
			inputs.put(ResearchPipelineState.RUN_ID, runId);
		}
		return inputs;
	}

	private OrchestratorResult toOrchestratorResult(ResearchPipelineState state, long durationMs) {
		return new OrchestratorResult(
				state.status(),
				state.report(),
				state.reviewJson(),
				state.researchBrief(),
				new PipelineMetadata(
						state.totalAgentCalls(),
						state.revisionCycles(),
						state.researcherConfidence(),
						durationMs),
				state.approvalPipelineId());
	}
}