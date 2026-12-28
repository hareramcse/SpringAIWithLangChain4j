package com.hs.spring_ai_prompt.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.input.PromptTemplate;

@Service
public class ChatServiceImpl implements ChatService {

	private static final String CODING_EXPERT_PROMPT = """
			As an expert in coding and programming. Always write programs in Java. \
			Now reply for this question: {{query}}
			""";

	private static final String TECH_QUESTION_PROMPT = """
			What is {{techName}}? Tell me also about {{techExample}}.
			""";

	private final ChatModel chatModel;
	private final String systemMessageText;
	private final PromptTemplate userMessageTemplate;

	public ChatServiceImpl(
			ChatModel chatModel,
			@Value("classpath:/prompts/system-message.st") Resource systemMessageResource,
			@Value("classpath:/prompts/user-message.st") Resource userMessageResource) throws IOException {
		this.chatModel = chatModel;
		this.systemMessageText = systemMessageResource.getContentAsString(StandardCharsets.UTF_8);
		this.userMessageTemplate = PromptTemplate.from(
				userMessageResource.getContentAsString(StandardCharsets.UTF_8));
	}

	@Override
	public String chat(String query) {
		String promptText = PromptTemplate.from(CODING_EXPERT_PROMPT)
				.apply(Map.of("query", query))
				.text();
		return chatModel.chat(promptText);
	}

	@Override
	public String userTemplateChat(String query) {
		return chat(
				SystemMessage.from("As an expert in cricket."),
				UserMessage.from(query));
	}

	@Override
	public String chatTemplate() {
		String userText = PromptTemplate.from(TECH_QUESTION_PROMPT)
				.apply(Map.of("techName", "Spring", "techExample", "spring exception"))
				.text();

		return chat(
				SystemMessage.from("You are a helpful coding assistant. You are an expert in coding."),
				UserMessage.from(userText));
	}

	@Override
	public String chatResourceTemplate() {
		String userText = userMessageTemplate
				.apply(Map.of("concept", "Python iteration"))
				.text();

		return chat(
				SystemMessage.from(systemMessageText),
				UserMessage.from(userText));
	}

	private String chat(ChatMessage... messages) {
		return chatModel.chat(ChatRequest.builder().messages(messages).build())
				.aiMessage()
				.text();
	}

}
