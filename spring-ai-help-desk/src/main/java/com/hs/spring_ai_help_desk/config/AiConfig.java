package com.hs.spring_ai_help_desk.config;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;

@Configuration
public class AiConfig {

	private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

	@Bean
	ChatMemoryProvider chatMemoryProvider(JdbcChatMemoryStore chatMemoryStore) {
		log.info("ChatMemoryStore bean created: {}", chatMemoryStore.getClass().getName());
		return memoryId -> MessageWindowChatMemory.builder()
				.id(memoryId)
				.maxMessages(15)
				.chatMemoryStore(chatMemoryStore)
				.build();
	}

	@Bean
	JdbcChatMemoryStore chatMemoryStore(DataSource dataSource) {
		return new JdbcChatMemoryStore(dataSource);
	}

}