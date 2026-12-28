package com.hs.spring_ai_chat_memory.config;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.hs.spring_ai_chat_memory.entity.ChatMemoryEntity;
import com.hs.spring_ai_chat_memory.repository.ChatMemoryRepository;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;

@Component
public class JpaChatMemoryStore implements ChatMemoryStore {

	private final ChatMemoryRepository repository;

	public JpaChatMemoryStore(ChatMemoryRepository repository) {
		this.repository = repository;
	}

	@Override
	public List<ChatMessage> getMessages(Object memoryId) {
		return repository.findById(id(memoryId))
				.map(entity -> ChatMessageDeserializer.messagesFromJson(entity.getMessages()))
				.orElseGet(ArrayList::new);
	}

	@Override
	public void updateMessages(Object memoryId, List<ChatMessage> messages) {
		String id = id(memoryId);
		ChatMemoryEntity entity = repository.findById(id).orElseGet(() -> {
			ChatMemoryEntity row = new ChatMemoryEntity();
			row.setMemoryId(id);
			return row;
		});
		entity.setMessages(ChatMessageSerializer.messagesToJson(messages));
		repository.save(entity);
	}

	@Override
	public void deleteMessages(Object memoryId) {
		repository.deleteById(id(memoryId));
	}

	private static String id(Object memoryId) {
		return memoryId.toString();
	}

}