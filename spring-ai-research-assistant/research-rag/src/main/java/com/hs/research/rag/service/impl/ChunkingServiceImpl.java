package com.hs.research.rag.service.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.hs.research.rag.service.ChunkingService;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.segment.TextSegment;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ChunkingServiceImpl implements ChunkingService {

	private static final int DEFAULT_CHUNK_SIZE = 500;
	private static final int DEFAULT_OVERLAP = 50;

	@Override
	public List<TextSegment> chunkDocument(Document document, int chunkSize, int overlap) {
		DocumentSplitter splitter = DocumentSplitters.recursive(chunkSize, overlap);
		List<TextSegment> segments = splitter.split(document);
		log.info("Chunked document into {} segments (chunkSize={}, overlap={})",
				segments.size(), chunkSize, overlap);
		return segments;
	}

	@Override
	public List<TextSegment> chunkDocument(Document document) {
		return chunkDocument(document, DEFAULT_CHUNK_SIZE, DEFAULT_OVERLAP);
	}

	@Override
	public List<TextSegment> chunkTextWithMetadata(String text, Map<String, String> metadata) {
		Document doc = Document.from(text, Metadata.from(metadata));
		List<TextSegment> segments = chunkDocument(doc);

		List<TextSegment> enrichedSegments = new ArrayList<>();
		for (int i = 0; i < segments.size(); i++) {
			Metadata segmentMeta = segments.get(i).metadata().copy();
			segmentMeta.put("chunk_index", String.valueOf(i));
			segmentMeta.put("total_chunks", String.valueOf(segments.size()));
			enrichedSegments.add(TextSegment.from(segments.get(i).text(), segmentMeta));
		}
		return enrichedSegments;
	}
}