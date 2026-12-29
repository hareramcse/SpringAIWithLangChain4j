package com.hs.research.agents.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.hs.research.agents.agent.ResearcherAgent.ResearchResult;

class ResearcherAgentTest {

	@Test
	void isFailedRetrievalWhenConfidenceNone() {
		var research = new ResearchResult("brief", List.of(), "NONE", null, List.of(), List.of());
		assertThat(ResearcherAgent.isFailedRetrieval(research)).isTrue();
	}

	@Test
	void isFailedRetrievalWhenBriefSaysNoRelevantInformation() {
		var research = new ResearchResult(
				"No relevant information found in knowledge base",
				List.of("s1"),
				"LOW",
				"ctx",
				List.of(),
				List.of());
		assertThat(ResearcherAgent.isFailedRetrieval(research)).isTrue();
	}

	@Test
	void isNotFailedRetrievalForUsableBrief() {
		var research = new ResearchResult(
				"Aurora uses Researcher → Writer → Reviewer.",
				List.of("s1"),
				"HIGH",
				"ctx",
				List.of("c1"),
				List.of());
		assertThat(ResearcherAgent.isFailedRetrieval(research)).isFalse();
	}
}