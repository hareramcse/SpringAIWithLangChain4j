package com.hs.research.agents.graph;

import static org.bsc.langgraph4j.GraphDefinition.END;
import static org.bsc.langgraph4j.GraphDefinition.START;
import static org.bsc.langgraph4j.action.AsyncEdgeAction.edge_async;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.hs.research.agents.agent.HumanApprovalGate;
import com.hs.research.agents.agent.ResearcherAgent;
import com.hs.research.agents.agent.ResearcherAgent.ResearchResult;
import com.hs.research.agents.agent.ReviewerAgent;
import com.hs.research.agents.agent.ReviewerAgent.ReviewResult;
import com.hs.research.agents.agent.WriterAgent;
import com.hs.research.agents.grounding.KnowledgeBaseGrounding;
import com.hs.research.agents.rag.CorrectiveRagQueryBuilder;
import com.hs.research.agents.support.PipelineLog;
import com.hs.research.common.progress.PipelineProgressCallback;

import org.springframework.beans.factory.annotation.Autowired;

import lombok.extern.slf4j.Slf4j;

/** Compiles Researcher → Writer → Reviewer graph (revision, corrective RAG, HITL). */
@Slf4j
@Component
public class ResearchPipelineGraphFactory {

	public static final int MAX_REVISION_CYCLES = 2;

	private static final Pattern RETRIEVAL_GAP_ISSUE = Pattern.compile(
			"\"type\"\\s*:\\s*\"(MISSING_INFO|UNSUPPORTED_CLAIM|HALLUCINATION)\"");

	private static final String NODE_RESEARCHER = "researcher";
	private static final String NODE_WRITER = "writer";
	private static final String NODE_REVIEWER = "reviewer";
	private static final String NODE_REVISER = "reviser";
	private static final String NODE_CORRECTIVE_RAG = "corrective_rag";
	private static final String NODE_FINISH_NO_DATA = "finish_no_data";
	private static final String NODE_FINALIZE_COMPLETED = "finalize_completed";
	private static final String NODE_FINALIZE_PARTIAL = "finalize_partial";
	public static final String HUMAN_APPROVAL_NODE = "human_approval";
	private static final String NODE_HUMAN_APPROVAL = HUMAN_APPROVAL_NODE;

	private final ResearcherAgent researcherAgent;
	private final WriterAgent writerAgent;
	private final ReviewerAgent reviewerAgent;
	private final HumanApprovalGate approvalGate;
	private final CorrectiveRagQueryBuilder correctiveRagQueryBuilder;
	private final PipelineProgressCallback progress;
	private final BaseCheckpointSaver checkpointSaver;
	private final double humanReviewThreshold;
	private final boolean forceHitlPause;
	private final int maxRagCorrectionCycles;

	private volatile CompiledGraph<ResearchPipelineState> compiledGraph;

	public ResearchPipelineGraphFactory(
			ResearcherAgent researcherAgent,
			WriterAgent writerAgent,
			ReviewerAgent reviewerAgent,
			HumanApprovalGate approvalGate,
			CorrectiveRagQueryBuilder correctiveRagQueryBuilder,
			@Autowired(required = false) PipelineProgressCallback progress,
			@Autowired(required = false) BaseCheckpointSaver checkpointSaver,
			@Value("${app.hitl.review-score-threshold:6.0}") double humanReviewThreshold,
			@Value("${app.hitl.force-pause:false}") boolean forceHitlPause,
			@Value("${app.rag.max-correction-cycles:1}") int maxRagCorrectionCycles) {
		this.researcherAgent = researcherAgent;
		this.writerAgent = writerAgent;
		this.reviewerAgent = reviewerAgent;
		this.approvalGate = approvalGate;
		this.correctiveRagQueryBuilder = correctiveRagQueryBuilder;
		this.progress = progress != null ? progress : PipelineProgressCallback.NOOP;
		this.checkpointSaver = checkpointSaver;
		this.humanReviewThreshold = humanReviewThreshold;
		this.forceHitlPause = forceHitlPause;
		this.maxRagCorrectionCycles = Math.max(0, maxRagCorrectionCycles);
	}

	public double humanReviewThreshold() {
		return humanReviewThreshold;
	}

	public CompiledGraph<ResearchPipelineState> compiledGraph() throws GraphStateException {
		CompiledGraph<ResearchPipelineState> graph = compiledGraph;
		if (graph == null) {
			synchronized (this) {
				graph = compiledGraph;
				if (graph == null) {
					CompileConfig.Builder compile = CompileConfig.builder();
					if (checkpointSaver != null) {
						compile.checkpointSaver(checkpointSaver)
								.interruptBefore(NODE_HUMAN_APPROVAL);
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
				.addNode(NODE_CORRECTIVE_RAG, node_async(this::correctiveRagNode))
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
						"corrective", NODE_CORRECTIVE_RAG,
						"revise", NODE_REVISER,
						"human", NODE_HUMAN_APPROVAL,
						"partial", NODE_FINALIZE_PARTIAL))
				.addConditionalEdges(NODE_CORRECTIVE_RAG, edge_async(this::routeAfterCorrectiveRag), Map.of(
						"no_data", NODE_FINISH_NO_DATA,
						"continue", NODE_WRITER,
						"reviser", NODE_REVISER))
				.addEdge(NODE_REVISER, NODE_REVIEWER)
				.addEdge(NODE_FINISH_NO_DATA, END)
				.addEdge(NODE_FINALIZE_COMPLETED, END)
				.addEdge(NODE_FINALIZE_PARTIAL, END)
				.addConditionalEdges(NODE_HUMAN_APPROVAL, edge_async(this::routeAfterHumanApproval), Map.of(
						"approved", NODE_FINALIZE_COMPLETED,
						"rejected", NODE_CORRECTIVE_RAG,
						"pending", END));
	}

	private void emitPhase(ResearchPipelineState state, String phase) {
		String runId = state.runId();
		if (runId != null && !runId.isBlank()) {
			progress.onPhase(runId, phase);
		}
	}

	private Map<String, Object> researcherNode(ResearchPipelineState state) {
		emitPhase(state, "RESEARCHER");
		ResearchResult research = researcherAgent.research(state.question());
		log.info("{}researcher confidence={} chunks={} abstained={}",
				PipelineLog.prefix(state.runId()),
				research.confidence(),
				research.chunkIds().size(),
				research.abstainedSubQuestions().size());
		return researchUpdates(state, research);
	}

	private Map<String, Object> correctiveRagNode(ResearchPipelineState state) {
		emitPhase(state, "RAG_CORRECT");
		int cycle = state.ragCorrectionCycles() + 1;
		String retrievalQuery = correctiveRagQueryBuilder.buildRetrievalQuery(
				state.question(), state.reviewJson(), state.humanFeedback());
		log.info("{}corrective_rag cycle={}/{} query='{}'",
				PipelineLog.prefix(state.runId()),
				cycle,
				maxRagCorrectionCycles,
				PipelineLog.clip(retrievalQuery, 80));
		ResearchResult research = researcherAgent.researchWithRetrievalQuery(state.question(), retrievalQuery);

		Map<String, Object> meta = new HashMap<>();
		meta.put(ResearchPipelineState.RAG_CORRECTION_CYCLES, cycle);
		meta.put(ResearchPipelineState.CORRECTIVE_RETRIEVAL_QUERY, retrievalQuery);
		meta.put(ResearchPipelineState.CORRECTIVE_FALLBACK, "");
		meta.put(ResearchPipelineState.HUMAN_APPROVAL_DECISION, "");

		if (ResearcherAgent.isFailedRetrieval(research) && hasUsablePriorBrief(state)) {
			log.warn("{}corrective_rag no better retrieval — fallback reviser",
					PipelineLog.prefix(state.runId()));
			meta.put(ResearchPipelineState.CORRECTIVE_FALLBACK, "reviser");
			return meta;
		}

		if (ResearcherAgent.isFailedRetrieval(research)) {
			return meta;
		}

		Map<String, Object> updates = researchUpdates(state, research);
		updates.putAll(meta);
		updates.put(ResearchPipelineState.REVISION_CYCLES, 0);
		updates.put(ResearchPipelineState.HUMAN_FEEDBACK, "");
		return updates;
	}

	private static boolean hasUsablePriorBrief(ResearchPipelineState state) {
		String brief = state.researchBrief();
		if (brief == null || brief.isBlank()) {
			return false;
		}
		return !"NONE".equals(state.researcherConfidence())
				&& !KnowledgeBaseGrounding.isInsufficient(brief)
				&& !brief.contains("No relevant information found");
	}

	private Map<String, Object> researchUpdates(ResearchPipelineState state, ResearchResult research) {
		Map<String, Object> updates = new HashMap<>();
		updates.put(ResearchPipelineState.RESEARCH_BRIEF, research.brief());
		updates.put(ResearchPipelineState.RESEARCHER_CONFIDENCE, research.confidence());
		updates.put(ResearchPipelineState.SOURCES, research.sources());
		updates.put(ResearchPipelineState.KB_CONTEXT, research.knowledgeBaseContext());
		updates.put(ResearchPipelineState.CHUNK_IDS, research.chunkIds());
		updates.put(ResearchPipelineState.ABSTAINED_SUB_QUESTIONS, research.abstainedSubQuestions());
		updates.put(ResearchPipelineState.TOTAL_AGENT_CALLS, state.totalAgentCalls() + 1);
		return updates;
	}

	private Map<String, Object> writerNode(ResearchPipelineState state) {
		emitPhase(state, "WRITER");
		String report = writerAgent.writeReport(
				state.researchBrief(),
				state.kbContext(),
				state.chunkIds(),
				state.abstainedSubQuestions());
		log.info("{}writer reportChars={}", PipelineLog.prefix(state.runId()), report.length());
		return Map.of(
				ResearchPipelineState.REPORT, report,
				ResearchPipelineState.TOTAL_AGENT_CALLS, state.totalAgentCalls() + 1);
	}

	private Map<String, Object> reviewerNode(ResearchPipelineState state) {
		emitPhase(state, "REVIEWER");
		ReviewResult review = reviewerAgent.review(
				state.question(), state.researchBrief(), state.report(), state.kbContext());
		log.info("{}reviewer verdict={} score={} revisionCycle={}",
				PipelineLog.prefix(state.runId()),
				review.verdict(),
				review.overallScore(),
				state.revisionCycles());
		return Map.of(
				ResearchPipelineState.REVIEW_JSON, review.reviewJson(),
				ResearchPipelineState.VERDICT, review.verdict(),
				ResearchPipelineState.OVERALL_SCORE, review.overallScore(),
				ResearchPipelineState.TOTAL_AGENT_CALLS, state.totalAgentCalls() + 1);
	}

	private Map<String, Object> reviserNode(ResearchPipelineState state) {
		emitPhase(state, "REVISER");
		String reviewFeedback = buildRevisionFeedback(state);
		String revised = writerAgent.reviseReport(state.report(), reviewFeedback, state.kbContext());
		log.info("{}reviser reportChars={} nextCycle={}",
				PipelineLog.prefix(state.runId()),
				revised.length(),
				state.revisionCycles() + 1);
		Map<String, Object> updates = new HashMap<>();
		updates.put(ResearchPipelineState.REPORT, revised);
		updates.put(ResearchPipelineState.REVISION_CYCLES, state.revisionCycles() + 1);
		updates.put(ResearchPipelineState.TOTAL_AGENT_CALLS, state.totalAgentCalls() + 1);
		updates.put(ResearchPipelineState.HUMAN_APPROVAL_DECISION, "");
		updates.put(ResearchPipelineState.APPROVAL_PIPELINE_ID, "");
		updates.put(ResearchPipelineState.HUMAN_FEEDBACK, "");
		return updates;
	}

	private static String buildRevisionFeedback(ResearchPipelineState state) {
		String human = state.humanFeedback();
		String automated = state.reviewJson();
		if (human == null || human.isBlank()) {
			return automated != null ? automated : "Improve the report quality and grounding.";
		}
		StringBuilder sb = new StringBuilder();
		sb.append("Human reviewer rejected this draft.\n\n## Human feedback\n").append(human.trim());
		if (automated != null && !automated.isBlank()) {
			sb.append("\n\n## Automated reviewer notes\n").append(automated);
		}
		return sb.toString();
	}

	private Map<String, Object> finishNoDataNode(ResearchPipelineState state) {
		log.info("{}no_data confidence={}", PipelineLog.prefix(state.runId()), state.researcherConfidence());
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
		String decision = state.humanApprovalDecision();
		if (decision != null && !decision.isBlank()) {
			String pipelineId = state.approvalPipelineId();
			log.info("{}HITL apply decision={} pipelineId={}",
					PipelineLog.prefix(state.runId()), decision, pipelineId);
			if ("APPROVED".equals(decision)) {
				return Map.of(
						ResearchPipelineState.STATUS, "COMPLETED",
						ResearchPipelineState.APPROVAL_PIPELINE_ID, pipelineId != null ? pipelineId : "");
			}
			if ("REJECTED".equals(decision)) {
				return Map.of(ResearchPipelineState.STATUS, "IN_REVISION");
			}
		}
		if (checkpointSaver == null) {
			String pipelineId = approvalGate.submitForApproval(
					state.question(),
					state.report(),
					state.reviewJson(),
					state.overallScore(),
					hitlThresholdReason(state),
					null);
			log.info("{}HITL queued (no checkpoint saver) pipelineId={} score={}",
					PipelineLog.prefix(state.runId()), pipelineId, state.overallScore());
			return Map.of(
					ResearchPipelineState.STATUS, "AWAITING_APPROVAL",
					ResearchPipelineState.APPROVAL_PIPELINE_ID, pipelineId);
		}
		log.warn("{}HITL interrupt expected — node ran without decision",
				PipelineLog.prefix(state.runId()));
		return Map.of(ResearchPipelineState.STATUS, "AWAITING_APPROVAL");
	}

	private String hitlThresholdReason(ResearchPipelineState state) {
		return "Review score (" + state.overallScore() + ") below threshold (" + humanReviewThreshold + ")";
	}

	private String routeAfterHumanApproval(ResearchPipelineState state) {
		String decision = state.humanApprovalDecision();
		if ("APPROVED".equals(decision)) {
			return "approved";
		}
		if ("REJECTED".equals(decision)) {
			return "rejected";
		}
		if ("AWAITING_APPROVAL".equals(state.status())) {
			return "pending";
		}
		return "pending";
	}

	private String routeAfterResearch(ResearchPipelineState state) {
		return lacksUsableResearch(state) ? "no_data" : "continue";
	}

	private static boolean lacksUsableResearch(ResearchPipelineState state) {
		if ("NONE".equals(state.researcherConfidence())) {
			return true;
		}
		String brief = state.researchBrief();
		if (KnowledgeBaseGrounding.isInsufficient(brief)) {
			return true;
		}
		return brief != null && brief.contains("No relevant information found");
	}

	private String routeAfterCorrectiveRag(ResearchPipelineState state) {
		if ("reviser".equals(state.correctiveFallback())) {
			return "reviser";
		}
		return routeAfterResearch(state);
	}

	private String routeAfterReview(ResearchPipelineState state) {
		if (forceHitlPause) {
			log.debug("{}route reviewer→human (force-pause)", PipelineLog.prefix(state.runId()));
			return "human";
		}
		String verdict = state.verdict();
		double score = state.overallScore();
		String route;
		if ("PASS".equals(verdict) && score > humanReviewThreshold) {
			route = "pass";
		} else if (needsCorrectiveRag(state)) {
			route = "corrective";
		} else if ("NEEDS_REVISION".equals(verdict) && state.revisionCycles() < MAX_REVISION_CYCLES) {
			route = "revise";
		} else if (needsHumanApproval(state)) {
			route = "human";
		} else {
			route = "partial";
		}
		log.debug("{}route reviewer→{} verdict={} score={}",
				PipelineLog.prefix(state.runId()), route, verdict, score);
		return route;
	}

	/** Uses in-graph Reviewer score (not Dokimos post-run eval). */
	private boolean needsHumanApproval(ResearchPipelineState state) {
		double score = state.overallScore();
		return score > 0 && score <= humanReviewThreshold;
	}

	/**
	 * Corrective RAG when retrieval likely missed evidence (FAIL or grounding issue types in review).
	 */
	private boolean needsCorrectiveRag(ResearchPipelineState state) {
		if (maxRagCorrectionCycles <= 0 || state.ragCorrectionCycles() >= maxRagCorrectionCycles) {
			return false;
		}
		if ("FAIL".equals(state.verdict())) {
			return true;
		}
		if (!hasRetrievalGapSignals(state.reviewJson())) {
			return false;
		}
		return state.overallScore() < 7.0;
	}

	private static boolean hasRetrievalGapSignals(String reviewJson) {
		if (reviewJson == null || reviewJson.isBlank()) {
			return false;
		}
		return RETRIEVAL_GAP_ISSUE.matcher(reviewJson).find();
	}
}