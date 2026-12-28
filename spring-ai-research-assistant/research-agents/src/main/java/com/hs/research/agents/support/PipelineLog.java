package com.hs.research.agents.support;

/** Compact, consistent prefixes for multi-agent pipeline logs. */
public final class PipelineLog {

	private PipelineLog() {
	}

	public static String prefix(String runId) {
		if (runId == null || runId.isBlank()) {
			return "[pipeline] ";
		}
		return "[pipeline run=" + runId + "] ";
	}

	public static String clip(String text, int maxLen) {
		if (text == null) {
			return "";
		}
		String oneLine = text.replace('\n', ' ').replaceAll("\\s+", " ").trim();
		if (oneLine.length() <= maxLen) {
			return oneLine;
		}
		return oneLine.substring(0, maxLen - 1) + "…";
	}
}