package com.hs.research.rag.service;

import java.util.List;

import com.hs.research.rag.data.DocumentVersion;

public interface ReindexService {

	List<DocumentVersion> findStaleDocuments(String currentModel);

	ReindexReport triggerReindex(String currentModel);

	IndexHealth getIndexHealth(String currentModel);

	record ReindexReport(int totalFound, int markedForReindex, int skipped, String message) {}

	record IndexHealth(long totalDocuments, long upToDate, long stale,
					   String currentModel, String status) {}
}