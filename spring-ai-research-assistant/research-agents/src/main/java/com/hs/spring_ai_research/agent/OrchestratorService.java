package com.hs.spring_ai_research.agent;

import java.util.Map;


import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.springframework.stereotype.Service;

import io.micrometer.observation.annotation.Observed;

import com.hs.spring_ai_research.graph.ResearchPipelineGraphFactory;
import com.hs.spring_ai_research.graph.ResearchPipelineState;
import com.hs.spring_ai_research.observability.CostTracker;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Entry point for the research pipeline. Execution is delegated to a LangGraph4j
 * {@link CompiledGraph} (Researcher → Writer → Reviewer, revision loop, human approval).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrchestratorService {

	private final CostTracker costTracker;
	private final ResearchPipelineGraphFactory graphFactory;

	/**
	 * Runs the full research pipeline for the given question.
	 *
	 * @param question the user's research question (already guardrail-sanitized)
	 * @return result containing the report, review, metadata, or an approval pipeline ID
	 */
	@Observed(name = "orchestrator.execute", contextualName = "langgraph-pipeline")
	public OrchestratorResult execute(String question) {
		String traceId = costTracker.startTrace("research-pipeline");
		long startTime = System.currentTimeMillis();

		log.info("=== LangGraph4j Orchestrator START: '{}' ===", question);

		try {
			CompiledGraph<ResearchPipelineState> graph = graphFactory.compiledGraph();
			Map<String, Object> inputs = Map.of(
					ResearchPipelineState.QUESTION, question,
					ResearchPipelineState.REVISION_CYCLES, 0,
					ResearchPipelineState.TOTAL_AGENT_CALLS, 0,
					ResearchPipelineState.STARTED_AT_MS, startTime);

			ResearchPipelineState finalState = graph.invoke(inputs)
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

	/** Full result returned by the orchestrator pipeline. */
	public record OrchestratorResult(
			/** COMPLETED, PARTIAL, AWAITING_APPROVAL, or NO_DATA */
			String status,
			/** The final report (null if NO_DATA) */
			String report,
			/** The reviewer's JSON assessment (null if skipped) */
			String review,
			/** Raw research brief from the Researcher agent */
			String researchBrief,
			/** Pipeline execution metrics */
			PipelineMetadata metadata,
			/** Non-null only when status is AWAITING_APPROVAL */
			String approvalPipelineId
	) {}

	/** Metrics collected during pipeline execution. */
	public record PipelineMetadata(
			int totalAgentCalls,
			int revisionCycles,
			String researcherConfidence,
			long durationMs
	) {}
}