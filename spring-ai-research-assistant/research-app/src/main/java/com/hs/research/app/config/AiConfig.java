package com.hs.research.app.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.openai.OpenAiChatModel;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Configuration
public class AiConfig {

	@Value("${langchain4j.open-ai.chat-model.api-key}")
	private String apiKey;

	@Bean("powerfulModel")
	public ChatModel powerfulModel(
			@Value("${app.models.powerful}") String modelName,
			List<ChatModelListener> chatModelListeners) {
		log.info("Initializing powerful model: {}", modelName);
		return OpenAiChatModel.builder()
				.apiKey(apiKey)
				.modelName(modelName)
				.temperature(0.0)
				.maxTokens(4000)
				.listeners(chatModelListeners)
				.build();
	}

	@Bean("fastModel")
	public ChatModel fastModel(
			@Value("${app.models.fast}") String modelName,
			List<ChatModelListener> chatModelListeners) {
		log.info("Initializing fast model: {}", modelName);
		return OpenAiChatModel.builder()
				.apiKey(apiKey)
				.modelName(modelName)
				.temperature(0.0)
				.maxTokens(2000)
				.listeners(chatModelListeners)
				.build();
	}
}