package com.hs.spring_ai_adviser.service;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.spring.AiService;
import reactor.core.publisher.Flux;

@AiService
public interface ChatService {

	String CODING_ASSISTANT = """
			You are a helpful coding assistant. Explain the concept in detail with examples.
			""";

	@SystemMessage(CODING_ASSISTANT)
	String chat(@UserMessage String query);

	@SystemMessage(CODING_ASSISTANT)
	Flux<String> streamChat(@UserMessage String query);

}