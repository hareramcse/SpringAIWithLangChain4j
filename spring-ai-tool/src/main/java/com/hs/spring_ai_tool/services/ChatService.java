package com.hs.spring_ai_tool.services;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;

@AiService
public interface ChatService {

	@SystemMessage("""
			You are a helpful assistant. When the user asks about weather, use the weather tool for the city they name.
			Summarize the tool result in plain language.
			""")
	String chat(@UserMessage String userQuery);

}