package com.hs.sequentialworkflow.workflow.qa;

import java.util.Map;

import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

public class QaState extends AgentState {

	public static final String QUESTION = "question";
	public static final String ANSWER = "answer";

	public static final Map<String, Channel<?>> SCHEMA = Map.of(
			QUESTION, Channels.bare(),
			ANSWER, Channels.bare());

	public QaState(Map<String, Object> init) {
		super(init);
	}

	public String question() {
		return value(QUESTION).map(Object::toString).orElse("");
	}

	public String answer() {
		return value(ANSWER).map(Object::toString).orElse(null);
	}
}