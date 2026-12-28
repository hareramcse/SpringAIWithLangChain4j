package com.hs.spring_ai_rag.bootstrap;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.hs.spring_ai_rag.helper.EmbeddingStoreHelper;
import com.hs.spring_ai_rag.service.DocumentLoader;
import com.hs.spring_ai_rag.service.DocumentTransformer;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.segment.TextSegment;

@Component
@ConditionalOnProperty(name = "app.rag.load-on-startup", havingValue = "true", matchIfMissing = true)
public class RagIndexBootstrap implements CommandLineRunner {

	private static final Logger log = LoggerFactory.getLogger(RagIndexBootstrap.class);

	private final EmbeddingStoreHelper embeddingStoreHelper;
	private final DocumentLoader documentLoader;
	private final DocumentTransformer documentTransformer;

	public RagIndexBootstrap(
			EmbeddingStoreHelper embeddingStoreHelper,
			DocumentLoader documentLoader,
			DocumentTransformer documentTransformer) {
		this.embeddingStoreHelper = embeddingStoreHelper;
		this.documentLoader = documentLoader;
		this.documentTransformer = documentTransformer;
	}

	@Override
	public void run(String... args) {
		if (embeddingStoreHelper.hasExistingData()) {
			log.info("Embedding store already has data; skipping index build.");
			return;
		}

		List<Document> documents = new ArrayList<>();
		documents.addAll(documentLoader.loadFromPdf());
		documents.addAll(documentLoader.loadFromJson());
		log.info("Loaded {} documents.", documents.size());

		List<TextSegment> segments = documentTransformer.toSegments(documents);
		log.info("Split into {} text segments.", segments.size());

		embeddingStoreHelper.embedAndStore(segments);
		log.info("RAG index ready.");
	}

}