package com.hs.research.rag.service;

import java.util.List;
import java.util.Map;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.segment.TextSegment;

public interface ChunkingService {

	List<TextSegment> chunkDocument(Document document, int chunkSize, int overlap);

	List<TextSegment> chunkDocument(Document document);

	List<TextSegment> chunkTextWithMetadata(String text, Map<String, String> metadata);
}