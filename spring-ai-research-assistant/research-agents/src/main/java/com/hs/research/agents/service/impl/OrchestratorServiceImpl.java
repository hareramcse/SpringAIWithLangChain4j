package com.hs.research.agents.service.impl;

import java.util.HashMap;
import java.util.Map;

import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.RunnableConfig;
import org.springframework.stereotype.Service;

import com.hs.research.agents.graph.ResearchPipelineGraphFactory;
import com.hs.research.agents.graph.ResearchPipelineState;
import com.hs.research.common.observability.CostTracker;
import com.hs.research.agents.service.OrchestratorService;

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
		return execute(question, null);
	}

	@Override
	public OrchestratorResult execute(String question, String runId) {
		String traceId = costTracker.startTrace("research-pipeline");
		long startTime = System.currentTimeMillis();

		log.info("=== LangGraph4j Orchestrator START: '{}' ===", question);

		try {
			CompiledGraph<ResearchPipelineState> graph = graphFactory.compiledGraph();
			Map<String, Object> inputs = new HashMap<>();
			inputs.put(ResearchPipelineState.QUESTION, question);
			inputs.put(ResearchPipelineState.REVISION_CYCLES, 0);
			inputs.put(ResearchPipelineState.TOTAL_AGENT_CALLS, 0);
			inputs.put(ResearchPipelineState.STARTED_AT_MS, startTime);
			if (runId != null && !runId.isBlank()) {
				inputs.put(ResearchPipelineState.RUN_ID, runId);
			}

			ResearchPipelineState finalState = graph
					.invoke(GraphInput.args(inputs), RunnableConfig.empty())
					.orElseThrow(() -> new IllegalStateException("LangGraph returned empty state"));

			long duration = System.currentTimeMillis() - startTime;
			log.info("=== LangGraph4j Orchestrator END: status={}, agents={}, revisions={}, duration={}ms ===",
					finalState.status(), finalState.totalAgentCalls(), finalState.revisionCycles(), duration);

			return toOrchestratorResult(finalState, duration);
		} catch (GraphStateException e) {
			throw new IllegalStateException("Failed to compile research pipeline graph", e);
		} finally {
			costTracker.endTrace(traceId);
		}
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