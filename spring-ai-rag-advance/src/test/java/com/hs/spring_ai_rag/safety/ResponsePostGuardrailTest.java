package com.hs.spring_ai_rag.safety;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.hs.spring_ai_rag.config.AppChatSafetyProperties;
import com.hs.spring_ai_rag.config.AppRagProperties;
import com.hs.spring_ai_rag.service.ChatService;

import dev.langchain4j.model.chat.ChatModel;

class ResponsePostGuardrailTest {

	private static AppRagProperties ragProps() {
		var retrieval = new AppRagProperties.Retrieval(0.38, 2, 8);
		var reranking = new AppRagProperties.Reranking(true, 4, null);
		var chunking = new AppRagProperties.Chunking(450, 40);
		var guardrail = new AppRagProperties.Guardrail(true, 0.22, "Not found in documents");
		return new AppRagProperties(retrieval, reranking, chunking, guardrail);
	}

	private static AppChatSafetyProperties safetyProps(boolean judgeEnabled) {
		return new AppChatSafetyProperties(true, 4000, 8000, List.of(), List.of(), judgeEnabled, "Rejected.", true);
	}

	@Test
	void noEvidenceReply_skipsLlmJudge_evenWhenJudgeWouldReject() {
		ChatModel alwaysUnsafe = new ChatModel() {
			@Override
			public String chat(String userMessage) {
				return "UNSAFE — not grounded";
			}
		};
		var guard = new ResponsePostGuardrail(safetyProps(true), ragProps(), alwaysUnsafe);

		String reply = guard.validate("obscure question", ChatService.NO_EVIDENCE_REPLY);

		assertThat(reply).isEqualTo(ChatService.NO_EVIDENCE_REPLY);
	}

	@Test
	void groundedReply_stillRejectedWhenJudgeSaysUnsafe() {
		ChatModel alwaysUnsafe = new ChatModel() {
			@Override
			public String chat(String userMessage) {
				return "UNSAFE";
			}
		};
		var guard = new ResponsePostGuardrail(safetyProps(true), ragProps(), alwaysUnsafe);

		assertThatThrownBy(() -> guard.validate("returns?", "You can return within 30 days."))
				.isInstanceOf(UnsafeResponseException.class);
	}
}