package com.hs.research.agents.rag;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;

/**
 * Builds a retrieval-oriented query when the first RAG pass missed evidence
 * (corrective RAG / CRAG-style reformulation before re-retrieval).
 */
@Slf4j
@Component
public class CorrectiveRagQueryBuilder {

	private final ChatModel fastModel;

	public CorrectiveRagQueryBuilder(@Qualifier("fastModel") ChatModel fastModel) {
		this.fastModel = fastModel;
	}

	public String buildRetrievalQuery(String originalQuestion, String reviewJson, String humanFeedback) {
		String prompt = """
				You improve search queries for a document knowledge base after a draft report failed review.

				Original user question:
				%s

				Automated review (JSON or notes):
				%s

				Human reviewer feedback (may be empty):
				%s

				Write ONE concise search query (max 2 sentences) that would retrieve missing facts,
				definitions, or evidence needed to fix grounding gaps. Use concrete nouns from the question.
				Return ONLY the query text.""".formatted(
				originalQuestion,
				StringUtils.hasText(reviewJson) ? reviewJson : "(none)",
				StringUtils.hasText(humanFeedback) ? humanFeedback : "(none)");

		String query = fastModel.chat(prompt).trim();
		if (!StringUtils.hasText(query) || query.length() > 500) {
			query = originalQuestion;
		}
		log.debug("corrective_rag built query len={}", query.length());
		return query;
	}
}