package com.hs.spring_ai_prompt.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.hs.spring_ai_prompt.service.ChatService;

@RestController
public class ChatController {

	private final ChatService chatService;

	public ChatController(ChatService chatService) {
		this.chatService = chatService;
	}

	@PostMapping("/chat")
	public ResponseEntity<String> chat(@RequestBody String query) {
		return ResponseEntity.ok(chatService.chat(query));
	}

	@PostMapping("/chat-user-template")
	public ResponseEntity<String> userTemplateChat(@RequestBody String query) {
		return ResponseEntity.ok(chatService.userTemplateChat(query));
	}

	@PostMapping("/chat-template")
	public ResponseEntity<String> chatTemplate() {
		return ResponseEntity.ok(chatService.chatTemplate());
	}

	@PostMapping("/chat-resource")
	public ResponseEntity<String> chatResource() {
		return ResponseEntity.ok(chatService.chatResourceTemplate());
	}

}
