package com.hs.iterativeworkflow.llm;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.hs.iterativeworkflow.domain.EvaluationOutcome;
import com.hs.iterativeworkflow.domain.PostEvaluation;

@Component
@ConditionalOnProperty(name = "app.llm.mock", havingValue = "true", matchIfMissing = true)
public class MockPostLlmClient implements PostLlmClient {

	@Override
	public String generatePost(String topic) {
		return "Agentic AI walked into a meeting and did everyone's job except buy coffee. Topic: " + topic
				+ " — still shorter than your standup. #AgenticAI";
	}

	@Override
	public PostEvaluation evaluatePost(String post) {
		if (post != null && post.contains("(rev 2)")) {
			return new PostEvaluation(
					EvaluationOutcome.APPROVED,
					"Mock critic: punchy enough for the feed.");
		}
		return new PostEvaluation(
				EvaluationOutcome.NEEDS_IMPROVEMENT,
				"Mock critic: add a sharper punchline; try a concrete relatable image.");
	}

	@Override
	public String optimizePost(String topic, String post, String feedback) {
		return "Your phone now has an intern that never sleeps. Agentic AI on " + topic
				+ " — less slide deck, more done. (rev 2) #AgenticAI";
	}
}