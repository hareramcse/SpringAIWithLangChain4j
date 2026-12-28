package com.hs.spring_ai_rag.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.chat.safety")
public record AppChatSafetyProperties(
		boolean enabled,
		int maxQueryChars,
		int maxResponseChars,
		List<String> extraBlockedQueryRegexes,
		List<String> extraBlockedResponseRegexes,
		boolean postLlmJudgeEnabled,
		String unsafeResponseFallback,
		boolean rejectUnsafeResponseWithError) {

	public AppChatSafetyProperties {
		if (extraBlockedQueryRegexes == null) {
			extraBlockedQueryRegexes = List.of();
		}
		if (extraBlockedResponseRegexes == null) {
			extraBlockedResponseRegexes = List.of();
		}
		if (unsafeResponseFallback == null) {
			unsafeResponseFallback = "Rejected.";
		}
	}
}