package com.hs.travel_agent.llm;

final class LlmJsonExtractor {

	private LlmJsonExtractor() {
	}

	static String extractJsonObject(String text) {
		if (text == null) {
			return "{}";
		}
		String trimmed = text.trim();
		if (trimmed.startsWith("```")) {
			int start = trimmed.indexOf('{');
			int end = trimmed.lastIndexOf('}');
			if (start >= 0 && end > start) {
				return trimmed.substring(start, end + 1);
			}
		}
		int start = trimmed.indexOf('{');
		int end = trimmed.lastIndexOf('}');
		if (start >= 0 && end > start) {
			return trimmed.substring(start, end + 1);
		}
		return trimmed;
	}
}