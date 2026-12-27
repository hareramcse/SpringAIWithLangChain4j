package com.hs.research.rag.service.impl;

import java.util.List;

import org.springframework.stereotype.Service;

import com.hs.research.rag.data.DocumentVersion;
import com.hs.research.rag.data.DocumentVersionRepository;
import com.hs.research.rag.service.ReindexService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReindexServiceImpl implements ReindexService {

	private final DocumentVersionRepository versionRepo;

	@Override
	public List<DocumentVersion> findStaleDocuments(String currentModel) {
		return versionRepo.findByEmbeddingModelNot(currentModel);
	}

	@Override
	public ReindexReport triggerReindex(String currentModel) {
		List<DocumentVersion> stale = findStaleDocuments(currentModel);

		if (stale.isEmpty()) {
			return new ReindexReport(0, 0, 0, "All documents are up-to-date with model: " + currentModel);
		}

		int marked = 0;
		int skipped = 0;

		for (DocumentVersion doc : stale) {
			if (doc.getStatus() == DocumentVersion.VersionStatus.ACTIVE) {
				doc.setStatus(DocumentVersion.VersionStatus.REINDEXING);
				versionRepo.save(doc);
				marked++;
				log.info("Marked for reindex: source='{}' (v{}), old model='{}'",
						doc.getSource(), doc.getVersion(), doc.getEmbeddingModel());
			} else {
				skipped++;
			}
		}

		return new ReindexReport(stale.size(), marked, skipped,
				"Reindex initiated. " + marked + " documents marked for re-embedding with model: " + currentModel);
	}

	@Override
	public IndexHealth getIndexHealth(String currentModel) {
		List<DocumentVersion> all = versionRepo.findByStatus(DocumentVersion.VersionStatus.ACTIVE);
		long upToDate = all.stream()
				.filter(d -> currentModel.equals(d.getEmbeddingModel()))
				.count();
		long stale = all.size() - upToDate;

		String status = stale == 0 ? "HEALTHY"
				: stale < all.size() / 2 ? "PARTIALLY_STALE" : "NEEDS_REINDEX";

		return new IndexHealth(all.size(), upToDate, stale, currentModel, status);
	}
}