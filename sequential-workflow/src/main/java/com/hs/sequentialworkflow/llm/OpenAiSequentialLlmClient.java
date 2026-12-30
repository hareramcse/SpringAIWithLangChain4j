package com.hs.sequentialworkflow.llm;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;

@Component
@ConditionalOnProperty(name = "app.llm.mock", havingValue = "false")
public class OpenAiSequentialLlmClient implements SequentialLlmClient {

	private final ChatModel chatModel;

	public OpenAiSequentialLlmClient(ChatModel chatModel) {
		this.chatModel = chatModel;
	}

	@Override
	public String answerQuestion(String question) {
		return chat("Answer the following question:\n" + question);
	}

	@Override
	public String createOutline(String title) {
		return chat("Generate a detailed outline for a blog on the topic - " + title);
	}

	@Override
	public String createBlog(String title, String outline) {
		return chat("Write a detailed blog on the title - " + title + " using the following outline:\n" + outline);
	}

	private String chat(String userPrompt) {
		return chatModel.chat(ChatRequest.builder().messages(UserMessage.from(userPrompt)).build())
				.aiMessage()
				.text();
	}
}