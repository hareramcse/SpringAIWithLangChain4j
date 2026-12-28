package com.hs.research.agents.tools;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/**
 * Tool: {@code grounding_audit} — deterministic unsupported-sentence check against KB context.
 */
@Component
public class GroundingAuditTool {

	private static final int MIN_SENTENCE_LEN = 25;
	private static final double SUPPORT_THRESHOLD = 0.12;

	public record AuditResult(
			int unsupportedCount,
			int checkedSentences,
			List<String> unsupportedSamples,
			String jsonFragment) {}

	public AuditResult audit(String report, String knowledgeBaseContext) {
		if (report == null || report.isBlank()) {
			return emptyAudit();
		}
		String kb = knowledgeBaseContext != null ? knowledgeBaseContext.toLowerCase(Locale.ROOT) : "";
		Set<String> kbTokens = tokenize(kb);
		List<String> unsupported = new ArrayList<>();
		String[] sentences = report.split("(?<=[.!?])\\s+");
		int checked = 0;
		for (String sentence : sentences) {
			String trimmed = sentence.trim();
			if (trimmed.length() < MIN_SENTENCE_LEN) {
				continue;
			}
			checked++;
			Set<String> sentTokens = tokenize(trimmed.toLowerCase(Locale.ROOT));
			if (sentTokens.isEmpty()) {
				continue;
			}
			long overlap = sentTokens.stream().filter(kbTokens::contains).count();
			double ratio = (double) overlap / sentTokens.size();
			if (ratio < SUPPORT_THRESHOLD) {
				unsupported.add(trimmed.length() > 120 ? trimmed.substring(0, 120) + "…" : trimmed);
			}
		}
		int unsupportedCount = unsupported.size();
		String samples = unsupported.stream()
				.limit(5)
				.map(s -> "\"" + s.replace("\"", "'") + "\"")
				.collect(Collectors.joining(", "));
		String json = """
				,"groundingAudit":{"tool":"grounding_audit","checkedSentences":%d,"unsupportedCount":%d,"unsupportedSamples":[%s]}"""
				.formatted(checked, unsupportedCount, samples);
		return new AuditResult(unsupportedCount, checked, unsupported, json);
	}

	private static AuditResult emptyAudit() {
		return new AuditResult(0, 0, List.of(),
				",\"groundingAudit\":{\"tool\":\"grounding_audit\",\"checkedSentences\":0,\"unsupportedCount\":0}");
	}

	private static Set<String> tokenize(String text) {
		if (text == null || text.isBlank()) {
			return Set.of();
		}
		return Arrays.stream(text.split("[^a-z0-9]+"))
				.filter(t -> t.length() > 3)
				.collect(Collectors.toSet());
	}
}