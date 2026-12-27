package com.hs.research.rag.service;

import java.util.List;

import dev.langchain4j.data.segment.TextSegment;

public interface ReRankingService {

	List<TextSegment> reRank(String query, List<TextSegment> candidates, int topK);

	List<RankedSegment> rank(String query, List<TextSegment> candidates, int topK);
}