package com.hs.sequentialworkflow.workflow.blog;

import java.util.Map;

import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

public class BlogState extends AgentState {

	public static final String TITLE = "title";
	public static final String OUTLINE = "outline";
	public static final String CONTENT = "content";

	public static final Map<String, Channel<?>> SCHEMA = Map.of(
			TITLE, Channels.bare(),
			OUTLINE, Channels.bare(),
			CONTENT, Channels.bare());

	public BlogState(Map<String, Object> init) {
		super(init);
	}

	public String title() {
		return value(TITLE).map(Object::toString).orElse("");
	}

	public String outline() {
		return value(OUTLINE).map(Object::toString).orElse(null);
	}

	public String content() {
		return value(CONTENT).map(Object::toString).orElse(null);
	}
}