package com.hs.research.agents.agent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;


import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import com.hs.research.agents.grounding.KnowledgeBaseGrounding;
import com.hs.research.agents.tools.ChunkEvidenceUtil;
import com.hs.research.agents.tools.SubQuestionResearchTool;
import com.hs.research.agents.tools.SubQuestionResearchTool.GatheredEvidence;
import com.hs.research.rag.service.AdvancedRagService;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;

/** LangGraph researcher node: hybrid RAG retrieval then LLM synthesis ({@code prompts/researcher-system.txt}). */
@Slf4j
@Component
public class ResearcherAgent {

	private final ChatModel powerfulModel;
	private final AdvancedRagService ragService;
	private final SubQuestionResearchTool subQuestionResearchTool;
	private final boolean strictKnowledgeBaseOnly;
	private final String systemPrompt;

	public ResearcherAgent(
			@Qualifier("powerfulModel") ChatModel powerfulModel,
			AdvancedRagService ragService,
			SubQuestionResearchTool subQuestionResearchTool,
			@Value("${app.rag.strict-knowledge-base-only}") boolean strictKnowledgeBaseOnly,
			@Value("classpath:prompts/researcher-system.txt") Resource systemPromptResource) throws Exception {
		this.powerfulModel = powerfulModel;
		this.ragService = ragService;
		this.subQuestionResearchTool = subQuestionResearchTool;
		this.strictKnowledgeBaseOnly = strictKnowledgeBaseOnly;
		this.systemPrompt = new String(systemPromptResource.getContentAsByteArray());
	}

	// ── Public API ──────────────────────────────────────────────────────────────

	/**
	 * Researches the given question by retrieving relevant documents and
	 * synthesizing a research brief via CoT prompting.
	 *
	 * @param question the user's research question
	 * @return research brief, source list, and confidence level (HIGH / MEDIUM / LOW / NONE)
	 */
	public ResearchResult research(String question) {
		return researchWithRetrievalQuery(question, question);
	}

	/**
	 * Corrective RAG: retrieve with a reformulated query, synthesize brief for the original question.
	 */
	public ResearchResult researchWithRetrievalQuery(String originalQuestion, String retrievalQuery) {
		log.info("Researcher Agent: retrieval query='{}' (question='{}')", retrievalQuery, originalQuestion);

		if (retrievalQuery.equals(originalQuestion)) {
			return researchWithSubQuestionTool(originalQuestion);
		}

		List<TextSegment> retrievedSegments = mergeRetrieval(retrievalQuery, originalQuestion);

		if (retrievedSegments.isEmpty()) {
			log.warn("Researcher Agent: no relevant documents found");
			return insufficientResult(
					"No relevant information found in the knowledge base for this question.");
		}

		String context = formatMarkedContext(retrievedSegments);
		List<String> chunkIds = retrievedSegments.stream().map(ChunkEvidenceUtil::chunkId).distinct().toList();
		String promptHead = strictKnowledgeBaseOnly
				? systemPrompt + "\n\n" + KnowledgeBaseGrounding.STRICT_RESEARCHER_ADDENDUM
				: systemPrompt;

		String fullPrompt = """
				%s

				## Context from Knowledge Base
				%s

				## User Question
				%s""".formatted(promptHead, context, originalQuestion);

		String researchBrief = powerfulModel.chat(fullPrompt);
		log.info("Researcher Agent: completed research brief ({} chars)", researchBrief.length());

		if (strictKnowledgeBaseOnly && KnowledgeBaseGrounding.isInsufficient(researchBrief)) {
			log.warn("Researcher Agent: primary brief insufficient — retrying extractive summary from chunks");
			researchBrief = extractiveBriefFromContext(context, originalQuestion);
			if (KnowledgeBaseGrounding.isInsufficient(researchBrief)) {
				return insufficientResult(
						"No relevant information found in the knowledge base for this question.");
			}
		}

		List<String> sources = retrievedSegments.stream()
				.map(s -> s.metadata().getString("source"))
				.filter(s -> s != null)
				.distinct()
				.collect(Collectors.toList());

		return new ResearchResult(
				researchBrief, sources, determineConfidence(retrievedSegments), context, chunkIds, List.of());
	}

	private ResearchResult researchWithSubQuestionTool(String originalQuestion) {
		log.info("Researcher Agent: tool answer_subquestion for '{}'", originalQuestion);
		GatheredEvidence gathered = subQuestionResearchTool.gather(originalQuestion, ragService);
		if (gathered.allAbstain()) {
			return insufficientResult("No relevant information found in the knowledge base for this question.");
		}
		List<String> abstained = gathered.answers().stream()
				.filter(SubQuestionResearchTool.SubQuestionAnswer::abstain)
				.map(SubQuestionResearchTool.SubQuestionAnswer::subQuestion)
				.toList();

		String promptHead = strictKnowledgeBaseOnly
				? systemPrompt + "\n\n" + KnowledgeBaseGrounding.STRICT_RESEARCHER_ADDENDUM
				: systemPrompt;
		String fullPrompt = """
				%s

				## Sub-question evidence (from tool: answer_subquestion)
				%s

				## User Question
				%s

				Synthesize a single research brief. Note any ABSTAIN sub-questions in a short Limitations line.""".formatted(
				promptHead, gathered.combinedMarkedContext(), originalQuestion);

		String researchBrief = powerfulModel.chat(fullPrompt);
		if (strictKnowledgeBaseOnly && KnowledgeBaseGrounding.isInsufficient(researchBrief)) {
			return insufficientResult("No relevant information found in the knowledge base for this question.");
		}
		List<String> sources = gathered.answers().stream()
				.flatMap(a -> a.chunkIds().stream())
				.distinct()
				.map(id -> "chunk:" + id)
				.toList();
		String confidence = gathered.allChunkIds().size() >= 4 ? "HIGH"
				: gathered.allChunkIds().size() >= 2 ? "MEDIUM" : "LOW";
		return new ResearchResult(
				researchBrief, sources, confidence, gathered.combinedMarkedContext(), gathered.allChunkIds(), abstained);
	}

	private static String formatMarkedContext(List<TextSegment> retrievedSegments) {
		return retrievedSegments.stream()
				.map(ChunkEvidenceUtil::markSegment)
				.collect(Collectors.joining("\n\n---\n\n"));
	}

	private String extractiveBriefFromContext(String context, String question) {
		String prompt = """
				You must answer ONLY using the context below. Quote or paraphrase facts that relate to the question.
				Include [Source: …] when present. If nothing in the context answers the question, reply with exactly:
				INSUFFICIENT_KB_EVIDENCE

				Context:
				%s

				Question: %s

				Research brief:""".formatted(context, question);
		return powerfulModel.chat(prompt);
	}

	public static boolean isFailedRetrieval(ResearchResult research) {
		if (research == null) {
			return true;
		}
		if ("NONE".equals(research.confidence())) {
			return true;
		}
		return KnowledgeBaseGrounding.isInsufficient(research.brief())
				|| (research.brief() != null && research.brief().contains("No relevant information found"));
	}

	private List<TextSegment> mergeRetrieval(String retrievalQuery, String originalQuestion) {
		Map<String, TextSegment> deduped = new LinkedHashMap<>();
		for (TextSegment segment : ragService.retrieve(retrievalQuery)) {
			deduped.putIfAbsent(segment.text(), segment);
		}
		if (!retrievalQuery.equals(originalQuestion)) {
			for (TextSegment segment : ragService.retrieve(originalQuestion)) {
				deduped.putIfAbsent(segment.text(), segment);
			}
		}
		return new ArrayList<>(deduped.values());
	}

	private static ResearchResult insufficientResult(String message) {
		return new ResearchResult(message, List.of(), "NONE", null, List.of(), List.of());
	}

	// ── Private helpers ─────────────────────────────────────────────────────────

	/** Confidence is based on how many relevant chunks were retrieved. */
	private String determineConfidence(List<TextSegment> segments) {
		if (segments.size() >= 4) return "HIGH";
		if (segments.size() >= 2) return "MEDIUM";
		return "LOW";
	}

	// ── Result record ───────────────────────────────────────────────────────────

	/**
	 * Output of the Researcher agent.
	 *
	 * @param brief      synthesized research findings from the knowledge base
	 * @param sources    distinct source names from the retrieved documents
	 * @param confidence HIGH (4+ chunks), MEDIUM (2-3), LOW (1), NONE (empty KB)
	 */
	public record ResearchResult(
			String brief,
			List<String> sources,
			String confidence,
			String knowledgeBaseContext,
			List<String> chunkIds,
			List<String> abstainedSubQuestions
	) {}
}
