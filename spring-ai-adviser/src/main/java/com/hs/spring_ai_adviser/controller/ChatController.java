package com.hs.spring_ai_adviser.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.hs.spring_ai_adviser.adviser.ChatAdvisor;
import com.hs.spring_ai_adviser.service.ChatService;

import reactor.core.publisher.Flux;

@RestController
public class ChatController {

	private final ChatService chatService;
	private final ChatAdvisor chatAdvisor;

	public ChatController(ChatService chatService, ChatAdvisor chatAdvisor) {
		this.chatService = chatService;
		this.chatAdvisor = chatAdvisor;
	}

	@PostMapping("/chat")
	public String chat(@RequestBody String query) {
		chatAdvisor.validate(query);
		return chatService.chat(query);
	}

	@PostMapping(value = "/stream-chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public Flux<String> streamChat(@RequestBody String query) {
		chatAdvisor.validate(query);
		return chatService.streamChat(query);
	}

}