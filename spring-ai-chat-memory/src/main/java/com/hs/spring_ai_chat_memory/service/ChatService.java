package com.hs.spring_ai_chat_memory.service;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;
import reactor.core.publisher.Flux;

@AiService
public interface ChatService {

	String CODING_ASSISTANT_SYSTEM_MESSAGE = """
			You are a helpful coding assistant. Explain the concept in detail with examples.
			""";

	@SystemMessage(CODING_ASSISTANT_SYSTEM_MESSAGE)
	String chat(@MemoryId String userId, @UserMessage String query);

	@SystemMessage(CODING_ASSISTANT_SYSTEM_MESSAGE)
	Flux<String> streamChat(@UserMessage String query);

}