package com.hs.research.rag.service;

import java.util.List;

import com.hs.research.rag.rag.MetadataFilter;

import dev.langchain4j.data.segment.TextSegment;

public interface AdvancedRagService {

	List<TextSegment> retrieve(String query);

	List<TextSegment> retrieve(String query, MetadataFilter.FilterCriteria filters);

	List<TextSegment> retrieveWithoutCompression(String query);

	String formatAsContext(List<TextSegment> segments);
}