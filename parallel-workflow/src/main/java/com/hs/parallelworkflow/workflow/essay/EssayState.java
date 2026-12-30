package com.hs.parallelworkflow.workflow.essay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

public class EssayState extends AgentState {

	public static final String ESSAY = "essay";
	public static final String LANGUAGE_FEEDBACK = "language_feedback";
	public static final String ANALYSIS_FEEDBACK = "analysis_feedback";
	public static final String CLARITY_FEEDBACK = "clarity_feedback";
	public static final String LANGUAGE_SCORE = "language_score";
	public static final String ANALYSIS_SCORE = "analysis_score";
	public static final String CLARITY_SCORE = "clarity_score";
	public static final String OVERALL_FEEDBACK = "overall_feedback";
	public static final String INDIVIDUAL_SCORES = "individual_scores";
	public static final String AVG_SCORE = "avg_score";

	public static final Map<String, Channel<?>> SCHEMA = buildSchema();

	private static Map<String, Channel<?>> buildSchema() {
		Map<String, Channel<?>> schema = new HashMap<>();
		schema.put(ESSAY, Channels.bare());
		schema.put(LANGUAGE_FEEDBACK, Channels.bare());
		schema.put(ANALYSIS_FEEDBACK, Channels.bare());
		schema.put(CLARITY_FEEDBACK, Channels.bare());
		schema.put(LANGUAGE_SCORE, Channels.bare());
		schema.put(ANALYSIS_SCORE, Channels.bare());
		schema.put(CLARITY_SCORE, Channels.bare());
		schema.put(OVERALL_FEEDBACK, Channels.bare());
		schema.put(INDIVIDUAL_SCORES, Channels.appender(ArrayList::new));
		schema.put(AVG_SCORE, Channels.bare());
		return Map.copyOf(schema);
	}

	public EssayState(Map<String, Object> init) {
		super(init);
	}

	public String essay() {
		return value(ESSAY).map(Object::toString).orElse("");
	}

	public String languageFeedback() {
		return value(LANGUAGE_FEEDBACK).map(Object::toString).orElse(null);
	}

	public String analysisFeedback() {
		return value(ANALYSIS_FEEDBACK).map(Object::toString).orElse(null);
	}

	public String clarityFeedback() {
		return value(CLARITY_FEEDBACK).map(Object::toString).orElse(null);
	}

	public Integer languageScore() {
		return intOrNull(LANGUAGE_SCORE);
	}

	public Integer analysisScore() {
		return intOrNull(ANALYSIS_SCORE);
	}

	public Integer clarityScore() {
		return intOrNull(CLARITY_SCORE);
	}

	public String overallFeedback() {
		return value(OVERALL_FEEDBACK).map(Object::toString).orElse(null);
	}

	@SuppressWarnings("unchecked")
	public List<Integer> individualScores() {
		return value(INDIVIDUAL_SCORES).map(v -> (List<Integer>) v).orElse(List.of());
	}

	public Double avgScore() {
		return value(AVG_SCORE).map(v -> v instanceof Number n ? n.doubleValue() : Double.parseDouble(v.toString())).orElse(null);
	}

	private Integer intOrNull(String key) {
		return value(key).map(v -> v instanceof Number n ? n.intValue() : Integer.parseInt(v.toString())).orElse(null);
	}
}