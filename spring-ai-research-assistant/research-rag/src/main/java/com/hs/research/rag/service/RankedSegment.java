package com.hs.research.rag.service;

import dev.langchain4j.data.segment.TextSegment;

/** Text segment with an LLM re-ranking relevance score (1–10). */
public record RankedSegment(TextSegment segment, int score) {
}