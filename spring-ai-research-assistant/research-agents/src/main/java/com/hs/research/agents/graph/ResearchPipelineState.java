package com.hs.research.agents.graph;

import java.util.List;
import java.util.Map;

import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

/**
 * Shared graph state for the research multi-agent pipeline (LangGraph4j).
 */
public class ResearchPipelineState extends AgentState {

	public static final String QUESTION = "question";
	public static final String RESEARCH_BRIEF = "research_brief";
	public static final String RESEARCHER_CONFIDENCE = "researcher_confidence";
	public static final String SOURCES = "sources";
	public static final String KB_CONTEXT = "kb_context";
	public static final String REPORT = "report";
	public static final String REVIEW_JSON = "review_json";
	public static final String VERDICT = "verdict";
	public static final String OVERALL_SCORE = "overall_score";
	public static final String REVISION_CYCLES = "revision_cycles";
	public static final String TOTAL_AGENT_CALLS = "total_agent_calls";
	public static final String STATUS = "status";
	public static final String APPROVAL_PIPELINE_ID = "approval_pipeline_id";
	public static final String STARTED_AT_MS = "started_at_ms";
	public static final String RUN_ID = "run_id";
	public static final String HUMAN_APPROVAL_DECISION = "human_approval_decision";
	public static final String HUMAN_FEEDBACK = "human_feedback";
	public static final String RAG_CORRECTION_CYCLES = "rag_correction_cycles";
	public static final String CORRECTIVE_RETRIEVAL_QUERY = "corrective_retrieval_query";
	public static final String CORRECTIVE_FALLBACK = "corrective_fallback";
	public static final String CHUNK_IDS = "chunk_ids";
	public static final String ABSTAINED_SUB_QUESTIONS = "abstained_sub_questions";

	public static final Map<String, Channel<?>> SCHEMA = Map.ofEntries(
			Map.entry(QUESTION, Channels.bare()),
			Map.entry(RESEARCH_BRIEF, Channels.bare()),
			Map.entry(RESEARCHER_CONFIDENCE, Channels.bare()),
			Map.entry(SOURCES, Channels.bare()),
			Map.entry(KB_CONTEXT, Channels.bare()),
			Map.entry(REPORT, Channels.bare()),
			Map.entry(REVIEW_JSON, Channels.bare()),
			Map.entry(VERDICT, Channels.bare()),
			Map.entry(OVERALL_SCORE, Channels.bare()),
			Map.entry(REVISION_CYCLES, Channels.bare()),
			Map.entry(TOTAL_AGENT_CALLS, Channels.bare()),
			Map.entry(STATUS, Channels.bare()),
			Map.entry(APPROVAL_PIPELINE_ID, Channels.bare()),
			Map.entry(STARTED_AT_MS, Channels.bare()),
			Map.entry(RUN_ID, Channels.bare()),
			Map.entry(HUMAN_APPROVAL_DECISION, Channels.bare()),
			Map.entry(HUMAN_FEEDBACK, Channels.bare()),
			Map.entry(RAG_CORRECTION_CYCLES, Channels.bare()),
			Map.entry(CORRECTIVE_RETRIEVAL_QUERY, Channels.bare()),
			Map.entry(CORRECTIVE_FALLBACK, Channels.bare()),
			Map.entry(CHUNK_IDS, Channels.bare()),
			Map.entry(ABSTAINED_SUB_QUESTIONS, Channels.bare()));

	public ResearchPipelineState(Map<String, Object> initData) {
		super(initData);
	}

	public String question() {
		return value(QUESTION).map(Object::toString).orElse("");
	}

	public String researchBrief() {
		return value(RESEARCH_BRIEF).map(Object::toString).orElse(null);
	}

	public String researcherConfidence() {
		return value(RESEARCHER_CONFIDENCE).map(Object::toString).orElse("NONE");
	}

	@SuppressWarnings("unchecked")
	public List<String> sources() {
		return value(SOURCES).map(v -> (List<String>) v).orElse(List.of());
	}

	public String kbContext() {
		return value(KB_CONTEXT).map(Object::toString).orElse(null);
	}

	@SuppressWarnings("unchecked")
	public List<String> chunkIds() {
		return value(CHUNK_IDS).map(v -> (List<String>) v).orElse(List.of());
	}

	@SuppressWarnings("unchecked")
	public List<String> abstainedSubQuestions() {
		return value(ABSTAINED_SUB_QUESTIONS).map(v -> (List<String>) v).orElse(List.of());
	}

	public String report() {
		return value(REPORT).map(Object::toString).orElse(null);
	}

	public String reviewJson() {
		return value(REVIEW_JSON).map(Object::toString).orElse(null);
	}

	public String verdict() {
		return value(VERDICT).map(Object::toString).orElse("");
	}

	public double overallScore() {
		return value(OVERALL_SCORE).map(v -> {
			if (v instanceof Number n) {
				return n.doubleValue();
			}
			return Double.parseDouble(v.toString());
		}).orElse(0.0);
	}

	public int revisionCycles() {
		return value(REVISION_CYCLES).map(v -> {
			if (v instanceof Number n) {
				return n.intValue();
			}
			return Integer.parseInt(v.toString());
		}).orElse(0);
	}

	public int totalAgentCalls() {
		return value(TOTAL_AGENT_CALLS).map(v -> {
			if (v instanceof Number n) {
				return n.intValue();
			}
			return Integer.parseInt(v.toString());
		}).orElse(0);
	}

	public String status() {
		return value(STATUS).map(Object::toString).orElse("");
	}

	public String approvalPipelineId() {
		return value(APPROVAL_PIPELINE_ID).map(Object::toString).orElse(null);
	}

	public String runId() {
		return value(RUN_ID).map(Object::toString).orElse("");
	}

	public String humanApprovalDecision() {
		return value(HUMAN_APPROVAL_DECISION).map(Object::toString).orElse(null);
	}

	public String humanFeedback() {
		return value(HUMAN_FEEDBACK).map(Object::toString).filter(s -> !s.isBlank()).orElse(null);
	}

	public int ragCorrectionCycles() {
		return value(RAG_CORRECTION_CYCLES).map(v -> {
			if (v instanceof Number n) {
				return n.intValue();
			}
			return Integer.parseInt(v.toString());
		}).orElse(0);
	}

	public String correctiveRetrievalQuery() {
		return value(CORRECTIVE_RETRIEVAL_QUERY).map(Object::toString).filter(s -> !s.isBlank()).orElse(null);
	}

	public String correctiveFallback() {
		return value(CORRECTIVE_FALLBACK).map(Object::toString).orElse("");
	}

	public long startedAtMs() {
		return value(STARTED_AT_MS).map(v -> {
			if (v instanceof Number n) {
				return n.longValue();
			}
			return Long.parseLong(v.toString());
		}).orElse(System.currentTimeMillis());
	}
}