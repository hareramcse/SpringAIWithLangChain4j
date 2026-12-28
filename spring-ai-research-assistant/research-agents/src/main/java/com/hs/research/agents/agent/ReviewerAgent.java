package com.hs.research.agents.agent;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import com.hs.research.agents.tools.GroundingAuditTool;
import com.hs.research.agents.tools.GroundingAuditTool.AuditResult;

import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;

/** LangGraph reviewer node: rubric-based JSON verdict (PASS / NEEDS_REVISION / FAIL). */
@Slf4j
@Component
public class ReviewerAgent {

	private final ChatModel powerfulModel;
	private final GroundingAuditTool groundingAuditTool;
	private final String systemPrompt;

	public ReviewerAgent(
			@Qualifier("powerfulModel") ChatModel powerfulModel,
			GroundingAuditTool groundingAuditTool,
			@Value("classpath:prompts/reviewer-system.txt") Resource systemPromptResource) throws Exception {
		this.powerfulModel = powerfulModel;
		this.groundingAuditTool = groundingAuditTool;
		this.systemPrompt = new String(systemPromptResource.getContentAsByteArray());
	}

	// ── Public API ──────────────────────────────────────────────────────────────

	/**
	 * Reviews a report by comparing it against the original question and research sources.
	 *
	 * @param originalQuestion  the user's original question
	 * @param researchFindings  the Researcher's brief (ground truth for faithfulness)
	 * @param report            the Writer's report to evaluate
	 * @return verdict (PASS / NEEDS_REVISION / FAIL) with overall score
	 */
	public ReviewResult review(String originalQuestion, String researchFindings, String report, String knowledgeBaseContext) {
		log.info("Reviewer Agent: reviewing report for question '{}'", originalQuestion);

		AuditResult audit = groundingAuditTool.audit(report, knowledgeBaseContext);
		if (audit.unsupportedCount() > 0) {
			log.warn("grounding_audit: {} unsupported sentences of {}", audit.unsupportedCount(), audit.checkedSentences());
		}

		String fullPrompt = """
				%s

				## Original Research Question
				%s

				## Research Findings (Sources)
				%s

				## Report to Review
				%s""".formatted(systemPrompt, originalQuestion, researchFindings, report);

		String reviewJson = powerfulModel.chat(fullPrompt);
		String cleaned = stripMarkdownFences(reviewJson);
		cleaned = attachGroundingAudit(cleaned, audit.jsonFragment());
		log.info("Reviewer Agent: review complete");

		String verdict = extractVerdict(cleaned);
		double score = extractOverallScore(cleaned);
		if (audit.unsupportedCount() >= 2 && "PASS".equals(verdict)) {
			verdict = "NEEDS_REVISION";
			score = Math.min(score, 5.0);
		}
		return new ReviewResult(cleaned, verdict, score);
	}

	private static String attachGroundingAudit(String reviewJson, String auditFragment) {
		if (reviewJson == null || reviewJson.isBlank()) {
			return "{" + auditFragment.replaceFirst("^,", "") + "}";
		}
		String trimmed = reviewJson.trim();
		if (trimmed.endsWith("}")) {
			return trimmed.substring(0, trimmed.length() - 1) + auditFragment + "}";
		}
		return trimmed + auditFragment;
	}

	// ── Private helpers ─────────────────────────────────────────────────────────

	/** Finds the verdict string in the JSON response. */
	private String extractVerdict(String reviewJson) {
		if (reviewJson.contains("\"PASS\"")) return "PASS";
		if (reviewJson.contains("\"FAIL\"")) return "FAIL";
		return "NEEDS_REVISION";
	}

	/**
	 * Extracts the numeric "overallScore" value from the JSON response using
	 * simple string parsing (avoids adding a JSON library dependency for one field).
	 */
	private double extractOverallScore(String reviewJson) {
		try {
			int idx = reviewJson.indexOf("\"overallScore\"");
			if (idx == -1) return 0.0;
			String afterKey = reviewJson.substring(idx + 15);
			int colonIdx = afterKey.indexOf(':');
			if (colonIdx == -1) return 0.0;
			String valueStr = afterKey.substring(colonIdx + 1).trim();
			StringBuilder number = new StringBuilder();
			for (char c : valueStr.toCharArray()) {
				if (Character.isDigit(c) || c == '.') {
					number.append(c);
				} else if (!number.isEmpty()) {
					break;
				}
			}
			return Double.parseDouble(number.toString());
		} catch (Exception e) {
			log.warn("Could not parse overall score from review, defaulting to 0: {}", e.getMessage());
			return 0.0;
		}
	}

	/** Strips markdown code fences from LLM responses. */
	private String stripMarkdownFences(String response) {
		String cleaned = response.trim();
		if (cleaned.startsWith("```json")) {
			cleaned = cleaned.substring(7);
		} else if (cleaned.startsWith("```")) {
			cleaned = cleaned.substring(3);
		}
		if (cleaned.endsWith("```")) {
			cleaned = cleaned.substring(0, cleaned.length() - 3);
		}
		return cleaned.trim();
	}

	// ── Result record ───────────────────────────────────────────────────────────

	/**
	 * Output of the Reviewer agent.
	 *
	 * @param reviewJson   full JSON review with per-dimension scores
	 * @param verdict      PASS, NEEDS_REVISION, or FAIL
	 * @param overallScore numeric score (0-10)
	 */
	public record ReviewResult(
			String reviewJson,
			String verdict,
			double overallScore
	) {}
}
