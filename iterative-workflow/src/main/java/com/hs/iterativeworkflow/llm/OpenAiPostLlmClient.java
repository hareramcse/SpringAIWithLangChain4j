package com.hs.iterativeworkflow.llm;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.hs.iterativeworkflow.domain.EvaluationOutcome;
import com.hs.iterativeworkflow.domain.PostEvaluation;

import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "app.llm.mock", havingValue = "false")
public class OpenAiPostLlmClient implements PostLlmClient {

	private final ChatModel chatModel;
	private final JsonMapper jsonMapper;

	public OpenAiPostLlmClient(ChatModel chatModel, JsonMapper jsonMapper) {
		this.chatModel = chatModel;
		this.jsonMapper = jsonMapper;
	}

	@Override
	public String generatePost(String topic) {
		return chat("""
				You are a funny and clever Facebook influencer.

				Write a short, original, and hilarious Facebook post on the topic: "%s".

				Rules:
				- Do NOT use question-answer format.
				- Max 500 characters.
				- Use observational humor, irony, sarcasm, or cultural references.
				- Use simple, day to day english
				""".formatted(topic));
	}

	@Override
	public PostEvaluation evaluatePost(String post) {
		String raw = chat("""
				You are a ruthless Facebook critic. Evaluate the post for humor, originality, virality, and format.

				Post: "%s"

				Be strict: default to NEEDS_IMPROVEMENT unless the post clearly meets every criterion.
				Do not approve a first draft unless it is exceptional.

				Respond with JSON only (evaluation must be exactly APPROVED or NEEDS_IMPROVEMENT):
				{"evaluation":"NEEDS_IMPROVEMENT","feedback":"one paragraph"}
				""".formatted(post.replace("\"", "'")));
		return parseEvaluation(raw);
	}

	@Override
	public String optimizePost(String topic, String post, String feedback) {
		return chat("""
				Improve the Facebook post based on this feedback:
				"%s"

				Topic: "%s"
				Original Post:
				%s

				Re-write as a short, viral-worthy Facebook post under 500 characters. Avoid Q&A style.
				""".formatted(feedback.replace("\"", "'"), topic, post));
	}

	private String chat(String userPrompt) {
		var response = chatModel.chat(ChatRequest.builder()
				.messages(SystemMessage.from("Follow the user instructions precisely."), UserMessage.from(userPrompt))
				.build());
		return response.aiMessage().text();
	}

	private PostEvaluation parseEvaluation(String raw) {
		try {
			String json = extractJsonObject(raw);
			JsonNode node = jsonMapper.readTree(json);
			EvaluationOutcome outcome = parseOutcome(node.path("evaluation").asString("NEEDS_IMPROVEMENT"));
			String feedback = node.path("feedback").asString("");
			return new PostEvaluation(outcome, feedback);
		} catch (Exception ex) {
			return new PostEvaluation(EvaluationOutcome.NEEDS_IMPROVEMENT, raw);
		}
	}

	private static EvaluationOutcome parseOutcome(String eval) {
		if (eval == null || eval.isBlank()) {
			return EvaluationOutcome.NEEDS_IMPROVEMENT;
		}
		String normalized = eval.trim().toUpperCase().replace('-', '_').replace(' ', '_');
		if ("APPROVED".equals(normalized) || "ACCEPT".equals(normalized) || "PASS".equals(normalized)) {
			return EvaluationOutcome.APPROVED;
		}
		return EvaluationOutcome.NEEDS_IMPROVEMENT;
	}

	private static String extractJsonObject(String text) {
		int start = text.indexOf('{');
		int end = text.lastIndexOf('}');
		if (start >= 0 && end > start) {
			return text.substring(start, end + 1);
		}
		return text;
	}
}