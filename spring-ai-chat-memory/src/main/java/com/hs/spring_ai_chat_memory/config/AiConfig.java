package com.hs.spring_ai_chat_memory.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;

@Configuration
public class AiConfig {

	@Bean
	ChatMemoryProvider chatMemoryProvider(
			ChatMemoryStore chatMemoryStore,
			@Value("${app.chat-memory.max-messages:10}") int maxMessages) {
		return memoryId -> MessageWindowChatMemory.builder()
				.id(memoryId)
				.maxMessages(maxMessages)
				.chatMemoryStore(chatMemoryStore)
				.build();
	}

}