package com.hs.research.agents.graph;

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

import com.hs.research.agents.agent.HumanApprovalGate;
import com.hs.research.agents.agent.ResearcherAgent;
import com.hs.research.agents.agent.ResearcherAgent.ResearchResult;
import com.hs.research.agents.agent.ReviewerAgent;
import com.hs.research.agents.agent.ReviewerAgent.ReviewResult;
import com.hs.research.agents.agent.WriterAgent;
import com.hs.research.agents.grounding.KnowledgeBaseGrounding;
import com.hs.research.common.progress.PipelineProgressCallback;

import org.springframework.beans.factory.annotation.Autowired;

import lombok.extern.slf4j.Slf4j;

/** Compiles the Researcher → Writer → Reviewer LangGraph4j graph (revision loop + HITL branch). */
@Slf4j
@Component
public class ResearchPipelineGraphFactory {

	static final int MAX_REVISION_CYCLES = 2;
	static final double HUMAN_REVIEW_THRESHOLD = 6.0;

	private static final String NODE_RESEARCHER = "researcher";
	private static final String NODE_WRITER = "writer";
	private static final String NODE_REVIEWER = "reviewer";
	private static final String NODE_REVISER = "reviser";
	private static final String NODE_FINISH_NO_DATA = "finish_no_data";
	private static final String NODE_FINALIZE_COMPLETED = "finalize_completed";
	private static final String NODE_FINALIZE_PARTIAL = "finalize_partial";
	private static final String NODE_HUMAN_APPROVAL = "human_approval";

	private final ResearcherAgent researcherAgent;
	private final WriterAgent writerAgent;
	private final ReviewerAgent reviewerAgent;
	private final HumanApprovalGate approvalGate;
	private final PipelineProgressCallback progress;
	private final BaseCheckpointSaver checkpointSaver;

	private volatile CompiledGraph<ResearchPipelineState> compiledGraph;

	public ResearchPipelineGraphFactory(
			ResearcherAgent researcherAgent,
			WriterAgent writerAgent,
			ReviewerAgent reviewerAgent,
			HumanApprovalGate approvalGate,
			@Autowired(required = false) PipelineProgressCallback progress,
			@Autowired(required = false) BaseCheckpointSaver checkpointSaver) {
		this.researcherAgent = researcherAgent;
		this.writerAgent = writerAgent;
		this.reviewerAgent = reviewerAgent;
		this.approvalGate = approvalGate;
		this.progress = progress != null ? progress : PipelineProgressCallback.NOOP;
		this.checkpointSaver = checkpointSaver;
	}

	public CompiledGraph<ResearchPipelineState> compiledGraph() throws GraphStateException {
		CompiledGraph<ResearchPipelineState> graph = compiledGraph;
		if (graph == null) {
			synchronized (this) {
				graph = compiledGraph;
				if (graph == null) {
					CompileConfig.Builder compile = CompileConfig.builder();
					if (checkpointSaver != null) {
						compile.checkpointSaver(checkpointSaver);
					}
					compiledGraph = graph = buildGraph().compile(compile.build());
				}
			}
		}
		return graph;
	}

	private StateGraph<ResearchPipelineState> buildGraph() throws GraphStateException {
		return new StateGraph<>(ResearchPipelineState.SCHEMA, ResearchPipelineState::new)
				.addNode(NODE_RESEARCHER, node_async(this::researcherNode))
				.addNode(NODE_WRITER, node_async(this::writerNode))
				.addNode(NODE_REVIEWER, node_async(this::reviewerNode))
				.addNode(NODE_REVISER, node_async(this::reviserNode))
				.addNode(NODE_FINISH_NO_DATA, node_async(this::finishNoDataNode))
				.addNode(NODE_FINALIZE_COMPLETED, node_async(this::finalizeCompletedNode))
				.addNode(NODE_FINALIZE_PARTIAL, node_async(this::finalizePartialNode))
				.addNode(NODE_HUMAN_APPROVAL, node_async(this::humanApprovalNode))
				.addEdge(START, NODE_RESEARCHER)
				.addConditionalEdges(NODE_RESEARCHER, edge_async(this::routeAfterResearch), Map.of(
						"no_data", NODE_FINISH_NO_DATA,
						"continue", NODE_WRITER))
				.addEdge(NODE_WRITER, NODE_REVIEWER)
				.addConditionalEdges(NODE_REVIEWER, edge_async(this::routeAfterReview), Map.of(
						"pass", NODE_FINALIZE_COMPLETED,
						"revise", NODE_REVISER,
						"human", NODE_HUMAN_APPROVAL,
						"partial", NODE_FINALIZE_PARTIAL))
				.addEdge(NODE_REVISER, NODE_REVIEWER)
				.addEdge(NODE_FINISH_NO_DATA, END)
				.addEdge(NODE_FINALIZE_COMPLETED, END)
				.addEdge(NODE_FINALIZE_PARTIAL, END)
				.addEdge(NODE_HUMAN_APPROVAL, END);
	}

	private void emitPhase(ResearchPipelineState state, String phase) {
		String runId = state.runId();
		if (runId != null && !runId.isBlank()) {
			progress.onPhase(runId, phase);
		}
	}

	private Map<String, Object> researcherNode(ResearchPipelineState state) {
		emitPhase(state, "RESEARCHER");
		log.info("LangGraph node '{}': question='{}'", NODE_RESEARCHER, state.question());
		ResearchResult research = researcherAgent.research(state.question());
		Map<String, Object> updates = new HashMap<>();
		updates.put(ResearchPipelineState.RESEARCH_BRIEF, research.brief());
		updates.put(ResearchPipelineState.RESEARCHER_CONFIDENCE, research.confidence());
		updates.put(ResearchPipelineState.SOURCES, research.sources());
		updates.put(ResearchPipelineState.KB_CONTEXT, research.knowledgeBaseContext());
		updates.put(ResearchPipelineState.TOTAL_AGENT_CALLS, state.totalAgentCalls() + 1);
		return updates;
	}

	private Map<String, Object> writerNode(ResearchPipelineState state) {
		emitPhase(state, "WRITER");
		log.info("LangGraph node '{}'", NODE_WRITER);
		String report = writerAgent.writeReport(state.researchBrief(), state.kbContext());
		return Map.of(
				ResearchPipelineState.REPORT, report,
				ResearchPipelineState.TOTAL_AGENT_CALLS, state.totalAgentCalls() + 1);
	}

	private Map<String, Object> reviewerNode(ResearchPipelineState state) {
		emitPhase(state, "REVIEWER");
		log.info("LangGraph node '{}' (revision cycles: {})", NODE_REVIEWER, state.revisionCycles());
		ReviewResult review = reviewerAgent.review(
				state.question(), state.researchBrief(), state.report());
		return Map.of(
				ResearchPipelineState.REVIEW_JSON, review.reviewJson(),
				ResearchPipelineState.VERDICT, review.verdict(),
				ResearchPipelineState.OVERALL_SCORE, review.overallScore(),
				ResearchPipelineState.TOTAL_AGENT_CALLS, state.totalAgentCalls() + 1);
	}

	private Map<String, Object> reviserNode(ResearchPipelineState state) {
		emitPhase(state, "REVISER");
		log.info("LangGraph node '{}'", NODE_REVISER);
		String revised = writerAgent.reviseReport(state.report(), state.reviewJson(), state.kbContext());
		return Map.of(
				ResearchPipelineState.REPORT, revised,
				ResearchPipelineState.REVISION_CYCLES, state.revisionCycles() + 1,
				ResearchPipelineState.TOTAL_AGENT_CALLS, state.totalAgentCalls() + 1);
	}

	private Map<String, Object> finishNoDataNode(ResearchPipelineState state) {
		log.info("LangGraph node '{}'", NODE_FINISH_NO_DATA);
		String message = state.researchBrief() != null && !state.researchBrief().isBlank()
				? state.researchBrief()
				: "No answer could be produced from the knowledge base for this question.";
		return Map.of(
				ResearchPipelineState.STATUS, "NO_DATA",
				ResearchPipelineState.REPORT, message);
	}

	private Map<String, Object> finalizeCompletedNode(ResearchPipelineState state) {
		return Map.of(ResearchPipelineState.STATUS, "COMPLETED");
	}

	private Map<String, Object> finalizePartialNode(ResearchPipelineState state) {
		return Map.of(ResearchPipelineState.STATUS, "PARTIAL");
	}

	private Map<String, Object> humanApprovalNode(ResearchPipelineState state) {
		String pipelineId = approvalGate.submitForApproval(
				state.question(),
				state.report(),
				state.reviewJson(),
				state.overallScore(),
				"Review score (" + state.overallScore()
						+ ") below threshold (" + HUMAN_REVIEW_THRESHOLD + ")");
		log.info("LangGraph node '{}': pipelineId={}", NODE_HUMAN_APPROVAL, pipelineId);
		return Map.of(
				ResearchPipelineState.STATUS, "AWAITING_APPROVAL",
				ResearchPipelineState.APPROVAL_PIPELINE_ID, pipelineId);
	}

	private String routeAfterResearch(ResearchPipelineState state) {
		if ("NONE".equals(state.researcherConfidence())
				|| KnowledgeBaseGrounding.isInsufficient(state.researchBrief())) {
			return "no_data";
		}
		return "continue";
	}

	private String routeAfterReview(ResearchPipelineState state) {
		String verdict = state.verdict();
		if ("PASS".equals(verdict)) {
			return "pass";
		}
		if ("NEEDS_REVISION".equals(verdict) && state.revisionCycles() < MAX_REVISION_CYCLES) {
			return "revise";
		}
		if (needsHumanApproval(state)) {
			return "human";
		}
		return "partial";
	}

	private boolean needsHumanApproval(ResearchPipelineState state) {
		return state.overallScore() > 0
				&& state.overallScore() < HUMAN_REVIEW_THRESHOLD
				&& !"PASS".equals(state.verdict());
	}
}