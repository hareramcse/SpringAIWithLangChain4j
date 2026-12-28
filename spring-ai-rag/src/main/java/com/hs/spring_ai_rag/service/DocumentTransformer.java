package com.hs.spring_ai_rag.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.segment.TextSegment;

@Service
public class DocumentTransformer {

	private static final DocumentSplitter SPLITTER = DocumentSplitters.recursive(300, 50);

	public List<TextSegment> toSegments(List<Document> documents) {
		List<TextSegment> segments = new ArrayList<>();
		for (Document document : documents) {
			segments.addAll(SPLITTER.split(document));
		}
		return segments;
	}

}