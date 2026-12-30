package com.hs.parallelworkflow.llm;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.hs.parallelworkflow.domain.CriterionEvaluation;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "app.llm.mock", havingValue = "false")
public class OpenAiEssayLlmClient implements EssayLlmClient {

	private final ChatModel chatModel;
	private final JsonMapper jsonMapper;

	public OpenAiEssayLlmClient(ChatModel chatModel, JsonMapper jsonMapper) {
		this.chatModel = chatModel;
		this.jsonMapper = jsonMapper;
	}

	@Override
	public CriterionEvaluation evaluateLanguage(String essay) {
		return evaluateCriterion(
				"Evaluate the language quality of the following essay. Provide detailed feedback and a score out of 10.",
				essay);
	}

	@Override
	public CriterionEvaluation evaluateAnalysis(String essay) {
		return evaluateCriterion(
				"Evaluate the depth of analysis of the following essay. Provide detailed feedback and a score out of 10.",
				essay);
	}

	@Override
	public CriterionEvaluation evaluateClarity(String essay) {
		return evaluateCriterion(
				"Evaluate the clarity of thought of the following essay. Provide detailed feedback and a score out of 10.",
				essay);
	}

	@Override
	public String summarizeOverallFeedback(String languageFeedback, String analysisFeedback, String clarityFeedback) {
		String prompt = """
				Based on the following feedbacks create a summarized feedback.
				language feedback - %s
				depth of analysis feedback - %s
				clarity of thought feedback - %s
				""".formatted(languageFeedback, analysisFeedback, clarityFeedback);
		return chat(prompt);
	}

	private CriterionEvaluation evaluateCriterion(String instruction, String essay) {
		String raw = chat(
				instruction + "\n\nRespond with JSON only: {\"score\": <0-10>, \"feedback\": \"...\"}\n\nEssay:\n" + essay);
		return parseCriterion(raw);
	}

	private CriterionEvaluation parseCriterion(String raw) {
		try {
			String json = extractJsonObject(raw);
			JsonNode node = jsonMapper.readTree(json);
			int score = Math.max(0, Math.min(10, node.path("score").asInt(0)));
			String feedback = node.path("feedback").asString("");
			return new CriterionEvaluation(score, feedback);
		} catch (Exception ex) {
			return new CriterionEvaluation(0, raw);
		}
	}

	private static String extractJsonObject(String raw) {
		int start = raw.indexOf('{');
		int end = raw.lastIndexOf('}');
		if (start >= 0 && end > start) {
			return raw.substring(start, end + 1);
		}
		return raw;
	}

	private String chat(String userPrompt) {
		return chatModel.chat(ChatRequest.builder().messages(UserMessage.from(userPrompt)).build()).aiMessage().text();
	}
}