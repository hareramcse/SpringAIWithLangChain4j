package com.hs.research.common.dto;

/** Snapshot of LangGraph pipeline state passed into workflow follow-up chat. */
public record PipelineChatContext(
		String question,
		String pipelineStatus,
		String researchBrief,
		String report,
		String reviewJson,
		String kbContext) {}