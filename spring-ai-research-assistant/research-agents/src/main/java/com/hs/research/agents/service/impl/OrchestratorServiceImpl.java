package com.hs.research.agents.service.impl;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.bsc.async.AsyncGenerator;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.GraphResult;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.NodeOutput;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.action.InterruptionMetadata;
import org.bsc.langgraph4j.state.StateSnapshot;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.hs.research.agents.agent.HumanApprovalGate;
import com.hs.research.agents.agent.HumanApprovalGate.ApprovalStatus;
import com.hs.research.agents.agent.HumanApprovalGate.PendingApproval;
import com.hs.research.agents.graph.ResearchPipelineGraphFactory;
import com.hs.research.agents.graph.ResearchPipelineState;
import com.hs.research.agents.service.OrchestratorService;
import com.hs.research.agents.support.PipelineLog;
import com.hs.research.common.observability.CostTracker;
import com.hs.research.common.progress.PipelineProgressCallback;
import com.hs.research.common.progress.RunEventPublisher;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class OrchestratorServiceImpl implements OrchestratorService {

	private static final Map<String, String> GRAPH_NODE_PHASE = Map.of(
			"researcher", "RESEARCHER",
			"corrective_rag", "RAG_CORRECT",
			"writer", "WRITER",
			"reviewer", "REVIEWER",
			"reviser", "REVISER",
			"human_approval", "HUMAN_APPROVAL",
			"finalize_completed", "OUTPUT_CHECK",
			"finalize_partial", "OUTPUT_CHECK");

	private final CostTracker costTracker;
	private final ResearchPipelineGraphFactory graphFactory;
	private final HumanApprovalGate approvalGate;
	private final PipelineProgressCallback progress;
	private final RunEventPublisher runEvents;

	public OrchestratorServiceImpl(
			CostTracker costTracker,
			ResearchPipelineGraphFactory graphFactory,
			HumanApprovalGate approvalGate,
			@Autowired(required = false) PipelineProgressCallback progress,
			@Autowired(required = false) RunEventPublisher runEvents) {
		this.costTracker = costTracker;
		this.graphFactory = graphFactory;
		this.approvalGate = approvalGate;
		this.progress = progress != null ? progress : PipelineProgressCallback.NOOP;
		this.runEvents = runEvents != null ? runEvents : RunEventPublisher.NOOP;
	}

	@Override
	public OrchestratorResult execute(String question) {
		return execute(question, null, null, false);
	}

	@Override
	public OrchestratorResult execute(String question, String runId, String graphThreadId, boolean resumeGraph) {
		String traceId = costTracker.startTrace("research-pipeline");
		long startTime = System.currentTimeMillis();
		boolean resumed = false;

		log.info("{}start question='{}' thread={}",
				PipelineLog.prefix(runId),
				PipelineLog.clip(question, 100),
				graphThreadId != null ? graphThreadId : "—");

		var usageBefore = costTracker.snapshot();
		try {
			CompiledGraph<ResearchPipelineState> graph = graphFactory.compiledGraph();
			RunnableConfig config = runnableConfig(graphThreadId);
			GraphInput input = GraphInput.args(newRunInputs(question, runId, startTime));

			if (resumeGraph && StringUtils.hasText(graphThreadId)) {
				Optional<StateSnapshot<ResearchPipelineState>> snapshot = graph.stateOf(config);
				if (snapshot.isPresent() && hasPendingWork(snapshot.get())) {
					resumed = true;
					input = resumeInput(runId);
					log.info("{}resume thread={} next={}",
							PipelineLog.prefix(runId), graphThreadId, snapshot.get().nextNodeId());
				} else {
					log.info("{}no checkpoint for thread={} — fresh run",
							PipelineLog.prefix(runId), graphThreadId);
				}
			}

			GraphResult graphResult = invokeWithGraphStream(graph, input, config, runId);
			long duration = System.currentTimeMillis() - startTime;

			if (graphResult.isInterruptionMetadata()) {
				InterruptionMetadata<ResearchPipelineState> interrupt = graphResult.asInterruptionMetadata();
				OrchestratorResult awaiting = handleHumanApprovalInterrupt(
						interrupt.state(), graphThreadId, runId, duration);
				logPipelineCost(runId, usageBefore, duration);
				log.info("{}paused HITL pipelineId={} score={} thread={}",
						PipelineLog.prefix(runId),
						awaiting.approvalPipelineId(),
						interrupt.state().overallScore(),
						graphThreadId);
				return awaiting;
			}

			ResearchPipelineState finalState = requireState(graphResult);
			logPipelineCost(runId, usageBefore, duration);
			log.info("{}done status={} agentCalls={} revisions={} ragCorrections={} {}ms resumed={}",
					PipelineLog.prefix(runId),
					finalState.status(),
					finalState.totalAgentCalls(),
					finalState.revisionCycles(),
					finalState.ragCorrectionCycles(),
					duration,
					resumed);

			return toOrchestratorResult(finalState, duration);
		} catch (GraphStateException e) {
			throw new IllegalStateException("Failed to compile research pipeline graph", e);
		} finally {
			costTracker.endTrace(traceId);
		}
	}

	@Override
	public Optional<String> resolveRunIdForGraphThread(String graphThreadId) {
		if (!StringUtils.hasText(graphThreadId)) {
			return Optional.empty();
		}
		try {
			CompiledGraph<ResearchPipelineState> graph = graphFactory.compiledGraph();
			RunnableConfig config = runnableConfig(graphThreadId);
			return graph.stateOf(config)
					.map(StateSnapshot::state)
					.map(ResearchPipelineState::runId)
					.filter(StringUtils::hasText);
		} catch (GraphStateException e) {
			log.debug("Could not read run id for thread {}: {}", graphThreadId, e.getMessage());
			return Optional.empty();
		}
	}

	@Override
	public OrchestratorResult resumeHumanApproval(String pipelineId, boolean approved, String feedback) {
		PendingApproval pending = approvalGate.getStatus(pipelineId);
		if (pending == null) {
			throw new IllegalArgumentException("Approval not found: " + pipelineId);
		}
		if (pending.status() != ApprovalStatus.PENDING) {
			throw new IllegalStateException("Approval " + pipelineId + " is already " + pending.status());
		}
		if (!StringUtils.hasText(pending.graphThreadId())) {
			approvalGate.decide(pipelineId, approved, feedback);
			throw new IllegalStateException(
					"No graph checkpoint for approval " + pipelineId + " — cannot resume LangGraph");
		}

		String traceId = costTracker.startTrace("research-pipeline-hitl-resume");
		long startTime = System.currentTimeMillis();
		var usageBefore = costTracker.snapshot();
		try {
			approvalGate.decide(pipelineId, approved, feedback);
			CompiledGraph<ResearchPipelineState> graph = graphFactory.compiledGraph();
			RunnableConfig config = runnableConfig(pending.graphThreadId());
			String runId = resolveRunIdForGraphThread(pending.graphThreadId()).orElse(null);
			if (runId != null && !runId.isBlank()) {
				progress.onPhase(runId, "HITL_RESUME");
				if (!approved) {
					progress.onPhase(runId, "RAG_CORRECT");
				}
			}
			Map<String, Object> updates = new HashMap<>();
			updates.put(ResearchPipelineState.HUMAN_APPROVAL_DECISION, approved ? "APPROVED" : "REJECTED");
			updates.put(ResearchPipelineState.APPROVAL_PIPELINE_ID, pipelineId);
			if (StringUtils.hasText(feedback)) {
				updates.put(ResearchPipelineState.HUMAN_FEEDBACK, feedback.trim());
			}

			GraphResult graphResult = invokeWithGraphStream(graph, GraphInput.resume(updates), config, runId);
			if (graphResult.isInterruptionMetadata()) {
				InterruptionMetadata<ResearchPipelineState> interrupt = graphResult.asInterruptionMetadata();
				long duration = System.currentTimeMillis() - startTime;
				logPipelineCost(runId, usageBefore, duration);
				log.info("{}HITL reject loop paused again pipelineId={}",
						PipelineLog.prefix(runId), pipelineId);
				return handleHumanApprovalInterrupt(
						interrupt.state(), pending.graphThreadId(), runId, duration);
			}
			ResearchPipelineState finalState = requireState(graphResult);
			long duration = System.currentTimeMillis() - startTime;
			logPipelineCost(runId, usageBefore, duration);
			log.info("{}HITL resume pipelineId={} decision={} status={} {}ms",
					PipelineLog.prefix(runId),
					pipelineId,
					approved ? "APPROVED" : "REJECTED",
					finalState.status(),
					duration);
			return toOrchestratorResult(finalState, duration);
		} catch (GraphStateException e) {
			throw new IllegalStateException("Failed to resume graph after human approval", e);
		} finally {
			costTracker.endTrace(traceId);
		}
	}

	private OrchestratorResult handleHumanApprovalInterrupt(
			ResearchPipelineState state, String graphThreadId, String runId, long durationMs) {
		if (runId != null && !runId.isBlank()) {
			progress.onPhase(runId, "HUMAN_APPROVAL");
		}
		String reason = "Review score (" + state.overallScore() + ") below threshold ("
				+ graphFactory.humanReviewThreshold() + ")";
		String pipelineId = approvalGate.submitForApproval(
				state.question(),
				state.report(),
				state.reviewJson(),
				state.overallScore(),
				reason,
				graphThreadId);
		return new OrchestratorResult(
				"AWAITING_APPROVAL",
				state.report(),
				state.reviewJson(),
				state.researchBrief(),
				new PipelineMetadata(
						state.totalAgentCalls(),
						state.revisionCycles(),
						state.researcherConfidence(),
						durationMs),
				pipelineId);
	}

	private static ResearchPipelineState requireState(GraphResult graphResult) {
		ResearchPipelineState state = graphResult.asState();
		if (state == null) {
			throw new IllegalStateException("LangGraph returned empty state");
		}
		return state;
	}

	private static boolean hasPendingWork(StateSnapshot<ResearchPipelineState> snapshot) {
		return snapshot != null && StringUtils.hasText(snapshot.nextNodeId());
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

	private GraphResult invokeWithGraphStream(
			CompiledGraph<ResearchPipelineState> graph,
			GraphInput input,
			RunnableConfig config,
			String runId) throws GraphStateException {
		AsyncGenerator<NodeOutput<ResearchPipelineState>> generator = graph.stream(input, config);
		for (NodeOutput<ResearchPipelineState> output : generator) {
			onGraphNodeOutput(output, runId);
		}
		return resolveGraphResult(generator, graph, input, config);
	}

	private void onGraphNodeOutput(NodeOutput<ResearchPipelineState> output, String runId) {
		if (!StringUtils.hasText(runId) || output == null || output.isSTART() || output.isEND()) {
			return;
		}
		String node = output.node();
		if (!StringUtils.hasText(node)) {
			return;
		}
		log.debug("{}node {}", PipelineLog.prefix(runId), node);
		runEvents.publishGraphNode(runId, node);
		String phase = GRAPH_NODE_PHASE.get(node);
		if (phase != null) {
			progress.onPhase(runId, phase);
		}
	}

	private static GraphResult resolveGraphResult(
			AsyncGenerator<NodeOutput<ResearchPipelineState>> generator,
			CompiledGraph<ResearchPipelineState> graph,
			GraphInput input,
			RunnableConfig config) throws GraphStateException {
		Object resultValue = AsyncGenerator.resultValue(generator).orElse(null);
		if (resultValue != null) {
			return GraphResult.from(resultValue);
		}
		Optional<NodeOutput<ResearchPipelineState>> finalOutput = graph.invokeFinal(input, config);
		if (finalOutput.isPresent()) {
			return GraphResult.from(finalOutput.get());
		}
		throw new IllegalStateException("LangGraph stream ended without a result");
	}

	private static Map<String, Object> newRunInputs(String question, String runId, long startTime) {
		Map<String, Object> inputs = new HashMap<>();
		inputs.put(ResearchPipelineState.QUESTION, question);
		inputs.put(ResearchPipelineState.REVISION_CYCLES, 0);
		inputs.put(ResearchPipelineState.RAG_CORRECTION_CYCLES, 0);
		inputs.put(ResearchPipelineState.TOTAL_AGENT_CALLS, 0);
		inputs.put(ResearchPipelineState.STARTED_AT_MS, startTime);
		if (runId != null && !runId.isBlank()) {
			inputs.put(ResearchPipelineState.RUN_ID, runId);
		}
		return inputs;
	}

	private void logPipelineCost(String runId, CostTracker.UsageSnapshot usageBefore, long durationMs) {
		CostTracker.RunUsage run = CostTracker.delta(usageBefore, costTracker.snapshot());
		if (run.callCount() == 0) {
			return;
		}
		log.info("{}llm {} calls tokens={}+{} cost=${} ({}ms)",
				PipelineLog.prefix(runId),
				run.callCount(),
				run.inputTokens(),
				run.outputTokens(),
				String.format("%.4f", run.costUsd()),
				durationMs);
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