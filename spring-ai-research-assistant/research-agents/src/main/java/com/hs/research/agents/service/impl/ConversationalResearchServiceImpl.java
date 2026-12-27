package com.hs.research.agents.service.impl;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.hs.research.agents.grounding.KnowledgeBaseGrounding;
import com.hs.research.agents.service.ConversationalResearchService;
import com.hs.research.common.dto.PipelineChatContext;
import com.hs.research.rag.service.AdvancedRagService;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.model.chat.ChatModel;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ConversationalResearchServiceImpl implements ConversationalResearchService {

	private final AdvancedRagService ragService;
	private final boolean strictKnowledgeBaseOnly;
	private final ChatMemoryProvider chatMemoryProvider;
	private final ChatModel fastModel;

	public ConversationalResearchServiceImpl(
			AdvancedRagService ragService,
			@Value("${app.rag.strict-knowledge-base-only}") boolean strictKnowledgeBaseOnly,
			ChatMemoryProvider chatMemoryProvider,
			@Qualifier("fastModel") ChatModel fastModel) {
		this.ragService = ragService;
		this.strictKnowledgeBaseOnly = strictKnowledgeBaseOnly;
		this.chatMemoryProvider = chatMemoryProvider;
		this.fastModel = fastModel;
	}

	@Override
	public String chatWithPipelineContext(String sessionId, String message, PipelineChatContext pipeline) {
		String systemText = strictKnowledgeBaseOnly
				? KnowledgeBaseGrounding.STRICT_CONVERSATION_SYSTEM
				: """
						You are a research assistant discussing an in-progress or completed pipeline run.
						Use the pipeline snapshot below and any extra knowledge base context.
						Be concise and cite sources when possible.
						""";

		List<TextSegment> extra = ragService.retrieve(message);
		String extraContext = extra.isEmpty() ? "(none)" : ragService.formatAsContext(extra);

		String snapshotBlock = """
				Original question: %s
				Pipeline status: %s

				Research brief:
				%s

				Report:
				%s

				Reviewer JSON:
				%s

				Knowledge base context used in graph:
				%s

				Additional retrieval for this message:
				%s
				""".formatted(
				nullToDash(pipeline.question()),
				nullToDash(pipeline.pipelineStatus()),
				nullToDash(pipeline.researchBrief()),
				nullToDash(pipeline.report()),
				nullToDash(pipeline.reviewJson()),
				nullToDash(pipeline.kbContext()),
				extraContext);

		String userContent = strictKnowledgeBaseOnly
				? snapshotBlock + "\nUser message:\n" + message
				: snapshotBlock + "\nUser message:\n" + message;

		ChatMemory memory = chatMemoryProvider.get(sessionId);
		List<ChatMessage> messages = new ArrayList<>();
		messages.add(SystemMessage.from(systemText));
		messages.addAll(memory.messages());
		messages.add(UserMessage.from(userContent));

		String answer = fastModel.chat(messages).aiMessage().text();
		memory.add(UserMessage.from(message));
		memory.add(AiMessage.from(answer));
		log.info("Workflow graph chat for session {} ({} chars)", sessionId, answer.length());
		return answer;
	}

	private static String nullToDash(String value) {
		return value != null && !value.isBlank() ? value : "—";
	}

	@Override
	public String chat(String sessionId, String message) {
		String systemText = strictKnowledgeBaseOnly
				? KnowledgeBaseGrounding.STRICT_CONVERSATION_SYSTEM
				: """
						You are a research assistant that helps users explore research findings.
						Prefer information from the knowledge base context when it is provided.
						Be concise and cite sources when possible.
						""";

		List<TextSegment> segments = ragService.retrieve(message);
		if (segments.isEmpty()) {
			return "The knowledge base has no relevant information for that question.";
		}
		String kbContext = ragService.formatAsContext(segments);

		String userContent = strictKnowledgeBaseOnly
				? """
						Knowledge base context (answer ONLY from this):
						%s

						User message:
						%s
						""".formatted(kbContext, message)
				: message;

		ChatMemory memory = chatMemoryProvider.get(sessionId);
		List<ChatMessage> messages = new ArrayList<>();
		messages.add(SystemMessage.from(systemText));
		messages.addAll(memory.messages());
		messages.add(UserMessage.from(userContent));

		String answer = fastModel.chat(messages).aiMessage().text();
		memory.add(UserMessage.from(message));
		memory.add(AiMessage.from(answer));
		log.info("Conversation reply for session {} ({} chars)", sessionId, answer.length());
		return answer;
	}
}