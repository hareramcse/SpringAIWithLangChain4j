package com.hs.spring_ai_chat_memory.service;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;

@AiService
public interface ChatService {

	@SystemMessage("You are a helpful query assistant. Answer the query correctly.")
	String chat(@MemoryId String userId, @UserMessage String query);

}