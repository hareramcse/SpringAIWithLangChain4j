package com.hs.spring_ai_chat_memory.controllers;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.hs.spring_ai_chat_memory.service.ChatService;

import reactor.core.publisher.Flux;

@RestController
public class ChatController {

	private final ChatService chatService;

	public ChatController(ChatService chatService) {
		this.chatService = chatService;
	}

	@PostMapping("/chat")
	public ResponseEntity<String> chat(
			@RequestBody String query,
			@RequestHeader("userId") String userId) {
		return ResponseEntity.ok(chatService.chat(userId, query));
	}

	@PostMapping(value = "/stream-chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public Flux<String> streamChat(@RequestBody String query) {
		return chatService.streamChat(query);
	}

}