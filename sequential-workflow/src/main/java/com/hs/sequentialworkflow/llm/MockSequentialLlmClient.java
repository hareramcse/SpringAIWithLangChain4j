package com.hs.sequentialworkflow.llm;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.llm.mock", havingValue = "true", matchIfMissing = true)
public class MockSequentialLlmClient implements SequentialLlmClient {

	@Override
	public String answerQuestion(String question) {
		return "Mock answer: Guido van Rossum created Python. (Question was: " + question + ")";
	}

	@Override
	public String createOutline(String title) {
		return """
				1. Introduction — %s
				2. Key trends
				3. Challenges
				4. Outlook
				""".formatted(title);
	}

	@Override
	public String createBlog(String title, String outline) {
		return """
				# %s

				(Mock blog — enable live LLM for full prose.)

				Based on outline:
				%s
				""".formatted(title, outline);
	}
}