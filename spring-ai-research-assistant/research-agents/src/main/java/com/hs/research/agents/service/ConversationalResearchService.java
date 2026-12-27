package com.hs.research.agents.service;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;
import dev.langchain4j.service.spring.AiServiceWiringMode;

@AiService(wiringMode = AiServiceWiringMode.EXPLICIT, chatModel = "fastModel",
		chatMemoryProvider = "chatMemoryProvider")
public interface ConversationalResearchService {

	@SystemMessage("""
			You are a research assistant that helps users explore and discuss research findings.
			You have context from a previous research report. Help the user by:
			- Answering follow-up questions about the research
			- Expanding on specific sections when asked
			- Providing summaries or comparisons
			- Suggesting related topics to explore

			Be concise and cite sources when possible.
			""")
	String chat(@MemoryId String sessionId, @UserMessage String message);
}