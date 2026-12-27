package com.hs.research.agents.service;

import org.springframework.web.multipart.MultipartFile;

public interface DocumentIngestionService {

	DocumentIngestResult ingestFile(MultipartFile file, String category);

	DocumentIngestResult ingestText(String text, String source, String category);
}