package com.hs.spring_ai_chat_memory.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.hs.spring_ai_chat_memory.repository.ChatMemoryRepository;

import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;

@Configuration
public class AiConfig {

	private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

	@Bean
	ChatMemoryStore chatMemoryStore(ChatMemoryRepository repository) {
		return new JpaChatMemoryStore(repository);
	}

	@Bean
	ChatMemoryProvider chatMemoryProvider(
			ChatMemoryStore chatMemoryStore,
			@Value("${app.chat-memory.max-messages:10}") int maxMessages) {
		log.info("Chat memory store: {}, max messages: {}",
				chatMemoryStore.getClass().getSimpleName(), maxMessages);
		return memoryId -> MessageWindowChatMemory.builder()
				.id(memoryId)
				.maxMessages(maxMessages)
				.chatMemoryStore(chatMemoryStore)
				.build();
	}

}