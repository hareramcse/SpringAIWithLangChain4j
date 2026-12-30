package com.hs.conditionalworkflow.workflow.moderation;

import java.util.Map;

import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

import com.hs.conditionalworkflow.domain.ContentFlag;

public class ModerationState extends AgentState {

	public static final String POST_CONTENT = "post_content";
	public static final String USER_REPUTATION = "user_reputation";
	public static final String FORMATTED_POST = "formatted_post";
	public static final String CONTENT_FLAG = "content_flag";
	public static final String RESULT = "result";

	public static final Map<String, Channel<?>> SCHEMA = Map.of(
			POST_CONTENT, Channels.bare(),
			USER_REPUTATION, Channels.bare(),
			FORMATTED_POST, Channels.bare(),
			CONTENT_FLAG, Channels.bare(),
			RESULT, Channels.bare());

	public ModerationState(Map<String, Object> init) {
		super(init);
	}

	public String postContent() {
		return value(POST_CONTENT).map(Object::toString).orElse("");
	}

	public String userReputation() {
		return value(USER_REPUTATION).map(Object::toString).orElse("");
	}

	public String formattedPost() {
		return value(FORMATTED_POST).map(Object::toString).orElse(null);
	}

	public ContentFlag contentFlag() {
		return value(CONTENT_FLAG).map(v -> v instanceof ContentFlag f ? f : ContentFlag.fromWire(v.toString())).orElse(null);
	}

	public String result() {
		return value(RESULT).map(Object::toString).orElse(null);
	}
}