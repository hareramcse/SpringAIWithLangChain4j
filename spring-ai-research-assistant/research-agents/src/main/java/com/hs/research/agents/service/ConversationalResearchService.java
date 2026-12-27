package com.hs.research.agents.service;

import com.hs.research.common.dto.PipelineChatContext;

public interface ConversationalResearchService {

	String chat(String sessionId, String message);

	/** Follow-up using LangGraph snapshot (brief, report, KB context) plus optional fresh retrieval. */
	String chatWithPipelineContext(String sessionId, String message, PipelineChatContext pipeline);
}