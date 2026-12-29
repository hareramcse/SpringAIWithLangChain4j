package com.hs.research.common.dto;

import java.util.List;

/** Classpath golden questions for manual or scripted RAG / pipeline regression. */
public record EvalGoldenSuite(
		String knowledgeBaseFixture,
		String ingestCategory,
		List<GoldenQuestion> questions) {

	public record GoldenQuestion(
			String id,
			String scenario,
			String question,
			String notes) {
	}
}