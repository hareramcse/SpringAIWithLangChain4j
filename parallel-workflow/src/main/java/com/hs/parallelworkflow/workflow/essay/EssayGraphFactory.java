package com.hs.parallelworkflow.workflow.essay;

import static org.bsc.langgraph4j.GraphDefinition.END;
import static org.bsc.langgraph4j.GraphDefinition.START;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.springframework.stereotype.Component;

import com.hs.parallelworkflow.domain.CriterionEvaluation;
import com.hs.parallelworkflow.llm.EssayLlmClient;

@Component
public class EssayGraphFactory {

	private static final String NODE_LANGUAGE = "evaluate_language";
	private static final String NODE_ANALYSIS = "evaluate_analysis";
	private static final String NODE_THOUGHT = "evaluate_thought";
	private static final String NODE_FINAL = "final_evaluation";

	private final EssayLlmClient llm;
	private final BaseCheckpointSaver checkpointSaver;
	private final AtomicReference<CompiledGraph<EssayState>> graph = new AtomicReference<>();

	public EssayGraphFactory(EssayLlmClient llm, BaseCheckpointSaver checkpointSaver) {
		this.llm = llm;
		this.checkpointSaver = checkpointSaver;
	}

	public CompiledGraph<EssayState> graph() throws GraphStateException {
		CompiledGraph<EssayState> cached = graph.get();
		if (cached != null) {
			return cached;
		}
		synchronized (this) {
			cached = graph.get();
			if (cached == null) {
				graph.set(cached = build().compile(CompileConfig.builder().checkpointSaver(checkpointSaver).build()));
			}
			return cached;
		}
	}

	private StateGraph<EssayState> build() throws GraphStateException {
		return new StateGraph<>(EssayState.SCHEMA, EssayState::new)
				.addNode(NODE_LANGUAGE, node_async(this::evaluateLanguage))
				.addNode(NODE_ANALYSIS, node_async(this::evaluateAnalysis))
				.addNode(NODE_THOUGHT, node_async(this::evaluateThought))
				.addNode(NODE_FINAL, node_async(this::finalEvaluation))
				.addEdge(START, NODE_LANGUAGE)
				.addEdge(START, NODE_ANALYSIS)
				.addEdge(START, NODE_THOUGHT)
				.addEdge(NODE_LANGUAGE, NODE_FINAL)
				.addEdge(NODE_ANALYSIS, NODE_FINAL)
				.addEdge(NODE_THOUGHT, NODE_FINAL)
				.addEdge(NODE_FINAL, END);
	}

	private Map<String, Object> evaluateLanguage(EssayState state) {
		return criterionUpdate(llm.evaluateLanguage(state.essay()), EssayState.LANGUAGE_FEEDBACK, EssayState.LANGUAGE_SCORE);
	}

	private Map<String, Object> evaluateAnalysis(EssayState state) {
		return criterionUpdate(llm.evaluateAnalysis(state.essay()), EssayState.ANALYSIS_FEEDBACK, EssayState.ANALYSIS_SCORE);
	}

	private Map<String, Object> evaluateThought(EssayState state) {
		return criterionUpdate(llm.evaluateClarity(state.essay()), EssayState.CLARITY_FEEDBACK, EssayState.CLARITY_SCORE);
	}

	private static Map<String, Object> criterionUpdate(CriterionEvaluation eval, String feedbackKey, String scoreKey) {
		Map<String, Object> update = new HashMap<>();
		update.put(feedbackKey, eval.feedback());
		update.put(scoreKey, eval.score());
		update.put(EssayState.INDIVIDUAL_SCORES, List.of(eval.score()));
		return update;
	}

	private Map<String, Object> finalEvaluation(EssayState state) {
		String overall = llm.summarizeOverallFeedback(
				state.languageFeedback() != null ? state.languageFeedback() : "",
				state.analysisFeedback() != null ? state.analysisFeedback() : "",
				state.clarityFeedback() != null ? state.clarityFeedback() : "");
		double avg = averageScores(state.languageScore(), state.analysisScore(), state.clarityScore());
		return Map.of(EssayState.OVERALL_FEEDBACK, overall, EssayState.AVG_SCORE, avg);
	}

	private static double averageScores(Integer language, Integer analysis, Integer clarity) {
		int count = 0;
		int sum = 0;
		if (language != null) {
			sum += language;
			count++;
		}
		if (analysis != null) {
			sum += analysis;
			count++;
		}
		if (clarity != null) {
			sum += clarity;
			count++;
		}
		return count == 0 ? 0.0 : (double) sum / count;
	}
}