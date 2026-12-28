package com.hs.research.agents.tools;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import com.hs.research.rag.service.AdvancedRagService;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;

/**
 * Tool: {@code answer_subquestion} — retrieve grounded snippets per sub-question (investigation, not one-shot RAG).
 */
@Slf4j
@Component
public class SubQuestionResearchTool {

	private static final int MAX_SUB_QUESTIONS = 3;

	private final ChatModel fastModel;

	public SubQuestionResearchTool(@Qualifier("fastModel") ChatModel fastModel) {
		this.fastModel = fastModel;
	}

	public record SubQuestionAnswer(
			String subQuestion,
			boolean abstain,
			List<String> chunkIds,
			String markedEvidence) {}

	/** Splits complex questions into up to three KB-focused sub-questions. */
	public List<String> splitSubQuestions(String question) {
		if (question == null || question.length() < 60) {
			return List.of(question != null ? question : "");
		}
		String prompt = """
				Split the research question into 1-%d short sub-questions answerable from a document knowledge base.
				Return ONLY the sub-questions, one per line, no numbering or bullets.
				Question: %s""".formatted(MAX_SUB_QUESTIONS, question.trim());
		String raw = fastModel.chat(prompt).trim();
		List<String> lines = raw.lines()
				.map(String::trim)
				.filter(l -> l.length() > 5)
				.limit(MAX_SUB_QUESTIONS)
				.toList();
		return lines.isEmpty() ? List.of(question) : lines;
	}

	public SubQuestionAnswer answerSubquestion(String subQuestion, AdvancedRagService ragService) {
		List<TextSegment> segments = ragService.retrieve(subQuestion);
		if (segments == null || segments.isEmpty()) {
			log.info("answer_subquestion: abstain (no chunks) for '{}'", subQuestion);
			return new SubQuestionAnswer(subQuestion, true, List.of(), "");
		}
		List<String> ids = new ArrayList<>();
		String marked = segments.stream()
				.map(seg -> {
					ids.add(ChunkEvidenceUtil.chunkId(seg));
					return ChunkEvidenceUtil.markSegment(seg);
				})
				.collect(Collectors.joining("\n\n---\n\n"));
		return new SubQuestionAnswer(subQuestion, false, ids, marked);
	}

	public record GatheredEvidence(List<String> subQuestions, List<SubQuestionAnswer> answers, List<String> allChunkIds,
			String combinedMarkedContext) {

		public boolean allAbstain() {
			return answers.stream().allMatch(SubQuestionAnswer::abstain);
		}
	}

	public GatheredEvidence gather(String mainQuestion, AdvancedRagService ragService) {
		List<String> subQuestions = splitSubQuestions(mainQuestion);
		Set<String> chunkIdSet = new LinkedHashSet<>();
		List<SubQuestionAnswer> answers = new ArrayList<>();
		StringBuilder combined = new StringBuilder();
		for (String sq : subQuestions) {
			SubQuestionAnswer ans = answerSubquestion(sq, ragService);
			answers.add(ans);
			chunkIdSet.addAll(ans.chunkIds());
			combined.append("### Sub-question: ").append(sq).append("\n");
			if (ans.abstain()) {
				combined.append("ABSTAIN (no knowledge-base evidence)\n\n");
			} else {
				combined.append(ans.markedEvidence()).append("\n\n");
			}
		}
		return new GatheredEvidence(subQuestions, answers, List.copyOf(chunkIdSet), combined.toString().trim());
	}
}