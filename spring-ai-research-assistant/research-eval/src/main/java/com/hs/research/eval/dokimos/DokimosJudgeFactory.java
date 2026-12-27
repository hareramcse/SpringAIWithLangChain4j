package com.hs.research.eval.dokimos;

import dev.dokimos.core.JudgeLM;
import dev.langchain4j.model.chat.ChatModel;

/** Wraps LangChain4j {@link ChatModel} for Dokimos {@link JudgeLM} (plain text replies). */
public final class DokimosJudgeFactory {

	private DokimosJudgeFactory() {
	}

	public static JudgeLM from(ChatModel model) {
		return prompt -> {
			String text = model.chat(prompt);
			if (text == null || text.isBlank()) {
				throw new IllegalStateException("Judge model returned an empty response");
			}
			return text.trim();
		};
	}
}