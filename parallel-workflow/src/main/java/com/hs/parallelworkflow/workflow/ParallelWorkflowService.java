package com.hs.parallelworkflow.workflow;

import java.util.List;
import java.util.Map;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.stereotype.Service;

import com.hs.parallelworkflow.api.dto.EssayRunRequest;
import com.hs.parallelworkflow.api.dto.EssayRunResponse;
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
		return new EssayRunResponse(
				request.essay(),
				state.languageFeedback(),
				state.analysisFeedback(),
				state.clarityFeedback(),
				state.overallFeedback(),
				List.copyOf(state.individualScores()),
				state.avgScore());
	}
}