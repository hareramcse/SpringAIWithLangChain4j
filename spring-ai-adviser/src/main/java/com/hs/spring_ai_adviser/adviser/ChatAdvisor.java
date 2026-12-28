package com.hs.spring_ai_adviser.adviser;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.hs.spring_ai_adviser.exception.BlockedContentException;

import dev.langchain4j.model.chat.listener.ChatModelErrorContext;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;

@Component
public class ChatAdvisor implements ChatModelListener {

	private static final Logger log = LoggerFactory.getLogger(ChatAdvisor.class);

	private final List<String> blockedWords;

	public ChatAdvisor(@Value("${app.safeguard.blocked-words:}") List<String> blockedWords) {
		this.blockedWords = blockedWords;
	}

	public void validate(String query) {
		if (containsBlockedContent(query)) {
			throw new BlockedContentException("Request blocked: query contains restricted content.");
		}
	}

	@Override
	public void onRequest(ChatModelRequestContext requestContext) {
		log.info("Chat request: {}", requestContext.chatRequest().messages());
	}

	@Override
	public void onResponse(ChatModelResponseContext responseContext) {
		var response = responseContext.chatResponse();
		log.info("Chat response: {}", response.aiMessage().text());
		if (response.tokenUsage() != null) {
			log.info("Tokens — prompt: {}, completion: {}, total: {}",
					response.tokenUsage().inputTokenCount(),
					response.tokenUsage().outputTokenCount(),
					response.tokenUsage().totalTokenCount());
		}
	}

	@Override
	public void onError(ChatModelErrorContext errorContext) {
		log.error("Chat model error", errorContext.error());
	}

	private boolean containsBlockedContent(String text) {
		if (text == null || text.isBlank() || blockedWords.isEmpty()) {
			return false;
		}
		String lower = text.toLowerCase();
		return blockedWords.stream()
				.map(String::toLowerCase)
				.anyMatch(lower::contains);
	}

}