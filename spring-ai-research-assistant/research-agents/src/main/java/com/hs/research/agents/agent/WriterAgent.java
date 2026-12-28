package com.hs.research.agents.agent;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.util.List;

import com.hs.research.agents.grounding.KnowledgeBaseGrounding;
import com.hs.research.agents.tools.ClaimSlotFillTool;
import com.hs.research.agents.tools.ClaimSlotFillTool.FilledSlots;
import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;

/** LangGraph writer node: draft and revise structured reports from the research brief. */
@Slf4j
@Component
public class WriterAgent {

	private final ChatModel powerfulModel;
	private final ClaimSlotFillTool claimSlotFillTool;
	private final boolean strictKnowledgeBaseOnly;
	private final String systemPrompt;

	public WriterAgent(
			@Qualifier("powerfulModel") ChatModel powerfulModel,
			ClaimSlotFillTool claimSlotFillTool,
			@Value("${app.rag.strict-knowledge-base-only}") boolean strictKnowledgeBaseOnly,
			@Value("classpath:prompts/writer-system.txt") Resource systemPromptResource) throws Exception {
		this.powerfulModel = powerfulModel;
		this.claimSlotFillTool = claimSlotFillTool;
		this.strictKnowledgeBaseOnly = strictKnowledgeBaseOnly;
		this.systemPrompt = new String(systemPromptResource.getContentAsByteArray());
	}

	// ── Public API ──────────────────────────────────────────────────────────────

	/**
	 * Generates the initial report from the Researcher's brief.
	 *
	 * @param researchBrief the synthesized research findings
	 * @return a JSON report string (markdown fences stripped)
	 */
	public String writeReport(
			String researchBrief,
			String knowledgeBaseContext,
			List<String> chunkIds,
			List<String> abstainedSubQuestions) {
		log.info("Writer Agent: generating report from research brief ({} chars)", researchBrief.length());

		FilledSlots slots = claimSlotFillTool.fillSlots(chunkIds, knowledgeBaseContext, abstainedSubQuestions);
		String slotBlock = claimSlotFillTool.formatForWriter(slots);
		String fullPrompt = buildReportPrompt(researchBrief, knowledgeBaseContext) + "\n\n" + slotBlock;

		String report = powerfulModel.chat(fullPrompt);
		log.info("Writer Agent: report generated ({} chars)", report.length());
		return stripMarkdownFences(report);
	}

	/**
	 * Revises an existing report based on Reviewer feedback.
	 * Called during the Orchestrator's revision loop.
	 *
	 * @param originalReport  the report to revise
	 * @param reviewFeedback  the Reviewer's JSON feedback
	 * @return a revised JSON report string
	 */
	public String reviseReport(String originalReport, String reviewFeedback, String knowledgeBaseContext) {
		log.info("Writer Agent: revising report based on reviewer feedback");

		String revisionPrompt = """
				%s

				## Previous Report
				%s

				## Reviewer Feedback
				%s

				Please revise the report addressing all the issues raised by the reviewer.
				Maintain the same JSON structure.""".formatted(
				buildPromptHeader(knowledgeBaseContext), originalReport, reviewFeedback);

		String revised = powerfulModel.chat(revisionPrompt);
		log.info("Writer Agent: revision complete ({} chars)", revised.length());
		return stripMarkdownFences(revised);
	}

	// ── Private helpers ─────────────────────────────────────────────────────────

	/**
	 * LLMs often wrap JSON in markdown code fences ({@code ```json ... ```}).
	 * This strips them so the result is parseable JSON.
	 */
	private String buildReportPrompt(String researchBrief, String knowledgeBaseContext) {
		return """
				%s

				## Research Brief to Transform
				%s""".formatted(buildPromptHeader(knowledgeBaseContext), researchBrief);
	}

	private String buildPromptHeader(String knowledgeBaseContext) {
		String head = strictKnowledgeBaseOnly
				? systemPrompt + "\n\n" + KnowledgeBaseGrounding.STRICT_WRITER_ADDENDUM
				: systemPrompt;
		if (!strictKnowledgeBaseOnly
				|| knowledgeBaseContext == null
				|| knowledgeBaseContext.isBlank()) {
			return head;
		}
		return head + """

				## Knowledge Base Context (only facts from here may appear in the report)
				%s""".formatted(knowledgeBaseContext);
	}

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
}
