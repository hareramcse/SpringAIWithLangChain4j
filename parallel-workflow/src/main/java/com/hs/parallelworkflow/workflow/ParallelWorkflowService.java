package com.hs.parallelworkflow.workflow;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.stereotype.Service;

import com.hs.parallelworkflow.api.dto.EssayRunRequest;
import com.hs.parallelworkflow.api.dto.EssayRunResponse;
import com.hs.parallelworkflow.api.dto.EssayWorkflowStep;
import com.hs.parallelworkflow.workflow.essay.EssayGraphFactory;
import com.hs.parallelworkflow.workflow.essay.EssayState;

@Service
public class ParallelWorkflowService {

	private final GraphInvoker invoker;
	private final EssayGraphFactory essayGraphFactory;

	public ParallelWorkflowService(GraphInvoker invoker, EssayGraphFactory essayGraphFactory) {
		this.invoker = invoker;
		this.essayGraphFactory = essayGraphFactory;
	}

	public EssayRunResponse runEssay(EssayRunRequest request) throws GraphStateException {
		EssayState state = invoker.invoke(essayGraphFactory.graph(), Map.of(EssayState.ESSAY, request.essay()));
		Integer lang = state.languageScore();
		Integer analysis = state.analysisScore();
		Integer clarity = state.clarityScore();
		List<Integer> scores = List.of(
				lang != null ? lang : 0,
				analysis != null ? analysis : 0,
				clarity != null ? clarity : 0);
		return new EssayRunResponse(
				request.essay(),
				state.languageFeedback(),
				state.analysisFeedback(),
				state.clarityFeedback(),
				state.overallFeedback(),
				scores,
				state.avgScore(),
				lang,
				analysis,
				clarity,
				buildSteps(state, lang, analysis, clarity));
	}

	private static List<EssayWorkflowStep> buildSteps(EssayState state, Integer lang, Integer analysis, Integer clarity) {
		var steps = new ArrayList<EssayWorkflowStep>();
		steps.add(new EssayWorkflowStep(
				1,
				"parallel",
				"evaluate_language",
				"Language quality",
				lang,
				state.languageFeedback()));
		steps.add(new EssayWorkflowStep(
				2,
				"parallel",
				"evaluate_analysis",
				"Depth of analysis",
				analysis,
				state.analysisFeedback()));
		steps.add(new EssayWorkflowStep(
				3,
				"parallel",
				"evaluate_thought",
				"Clarity of thought",
				clarity,
				state.clarityFeedback()));
		String avgDetail = "Average score = (%s + %s + %s) / 3 → %s"
				.formatted(
						lang != null ? lang : "—",
						analysis != null ? analysis : "—",
						clarity != null ? clarity : "—",
						state.avgScore() != null ? state.avgScore() : "—");
		steps.add(new EssayWorkflowStep(
				4,
				"join",
				"final_evaluation",
				"Overall summary",
				null,
				(state.overallFeedback() != null ? state.overallFeedback() + "\n\n" : "") + avgDetail));
		return List.copyOf(steps);
	}
}