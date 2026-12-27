package com.hs.research.app.config;

import org.springframework.stereotype.Component;

import com.hs.research.common.observability.TraceInterceptor;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;

/**
 * Feeds {@link com.hs.research.common.observability.CostTracker} and {@link TraceInterceptor}
 * from every LangChain4j {@link dev.langchain4j.model.chat.ChatModel} response.
 */
@Component
public class CostTrackingChatModelListener implements ChatModelListener {

	private static final Object START_TIME_KEY = new Object();

	private final TraceInterceptor traceInterceptor;

	public CostTrackingChatModelListener(TraceInterceptor traceInterceptor) {
		this.traceInterceptor = traceInterceptor;
	}

	@Override
	public void onRequest(ChatModelRequestContext requestContext) {
		requestContext.attributes().put(START_TIME_KEY, System.currentTimeMillis());
	}

	@Override
	public void onResponse(ChatModelResponseContext responseContext) {
		ChatResponse chatResponse = responseContext.chatResponse();
		long latencyMs = latencyMs(responseContext);

		String model = chatResponse.metadata() != null && chatResponse.metadata().modelName() != null
				? chatResponse.metadata().modelName()
				: "unknown";
		TokenUsage usage = chatResponse.metadata() != null ? chatResponse.metadata().tokenUsage() : null;

		String promptText = messagesText(responseContext.chatRequest().messages());
		String responseText = chatResponse.aiMessage() != null ? chatResponse.aiMessage().text() : "";

		int inputTokens = tokenCount(usage != null ? usage.inputTokenCount() : null, promptText);
		int outputTokens = tokenCount(usage != null ? usage.outputTokenCount() : null, responseText);

		traceInterceptor.recordObservedCall(
				"chat-model", model, inputTokens, outputTokens,
				latencyMs, promptText, responseText, true, null);
	}

	private static long latencyMs(ChatModelResponseContext responseContext) {
		Object started = responseContext.attributes().get(START_TIME_KEY);
		if (started instanceof Long startMs) {
			return Math.max(0, System.currentTimeMillis() - startMs);
		}
		return 0;
	}

	private static int tokenCount(Integer fromApi, String fallbackText) {
		if (fromApi != null && fromApi > 0) {
			return fromApi;
		}
		return estimateTokens(fallbackText);
	}

	private static int estimateTokens(String text) {
		if (text == null || text.isBlank()) {
			return 0;
		}
		return Math.max(1, text.length() / 4);
	}

	private static String messagesText(java.util.List<ChatMessage> messages) {
		if (messages == null || messages.isEmpty()) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		for (ChatMessage message : messages) {
			if (!sb.isEmpty()) {
				sb.append('\n');
			}
			sb.append(message);
		}
		return sb.toString();
	}
}