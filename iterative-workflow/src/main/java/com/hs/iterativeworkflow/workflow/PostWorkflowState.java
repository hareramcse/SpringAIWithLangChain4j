package com.hs.iterativeworkflow.workflow;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

import com.hs.iterativeworkflow.domain.EvaluationOutcome;

public class PostWorkflowState extends AgentState {

	public static final String TOPIC = "topic";
	public static final String POST = "post";
	public static final String EVALUATION = "evaluation";
	public static final String FEEDBACK = "feedback";
	public static final String ITERATION = "iteration";
	public static final String MAX_ITERATION = "max_iteration";
	public static final String POST_HISTORY = "post_history";
	public static final String FEEDBACK_HISTORY = "feedback_history";
	public static final String EVALUATION_HISTORY = "evaluation_history";

	public static final Map<String, Channel<?>> SCHEMA = Map.of(
			TOPIC, Channels.bare(),
			POST, Channels.bare(),
			EVALUATION, Channels.bare(),
			FEEDBACK, Channels.bare(),
			ITERATION, Channels.bare(),
			MAX_ITERATION, Channels.bare(),
			POST_HISTORY, Channels.appender(ArrayList::new),
			FEEDBACK_HISTORY, Channels.appender(ArrayList::new),
			EVALUATION_HISTORY, Channels.appender(ArrayList::new));

	public PostWorkflowState(Map<String, Object> initData) {
		super(initData);
	}

	public String topic() {
		return value(TOPIC).map(Object::toString).orElse("");
	}

	public String post() {
		return value(POST).map(Object::toString).orElse(null);
	}

	public EvaluationOutcome evaluation() {
		return value(EVALUATION)
				.map(v -> v instanceof EvaluationOutcome eo ? eo : EvaluationOutcome.valueOf(v.toString()))
				.orElse(null);
	}

	public String feedback() {
		return value(FEEDBACK).map(Object::toString).orElse(null);
	}

	public int iteration() {
		return value(ITERATION).map(v -> v instanceof Number n ? n.intValue() : Integer.parseInt(v.toString())).orElse(1);
	}

	public int maxIteration() {
		return value(MAX_ITERATION)
				.map(v -> v instanceof Number n ? n.intValue() : Integer.parseInt(v.toString()))
				.orElse(5);
	}

	@SuppressWarnings("unchecked")
	public List<String> postHistory() {
		return value(POST_HISTORY).map(v -> (List<String>) v).orElse(List.of());
	}

	@SuppressWarnings("unchecked")
	public List<String> feedbackHistory() {
		return value(FEEDBACK_HISTORY).map(v -> (List<String>) v).orElse(List.of());
	}

	@SuppressWarnings("unchecked")
	public List<EvaluationOutcome> evaluationHistory() {
		return value(EVALUATION_HISTORY)
				.map(v -> ((List<?>) v).stream()
						.map(item -> item instanceof EvaluationOutcome eo ? eo : EvaluationOutcome.valueOf(item.toString()))
						.toList())
				.orElse(List.of());
	}
}