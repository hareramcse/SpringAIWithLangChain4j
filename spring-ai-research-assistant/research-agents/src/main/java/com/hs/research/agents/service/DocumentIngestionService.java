package com.hs.research.agents.service;

import org.springframework.web.multipart.MultipartFile;

public interface DocumentIngestionService {

	int ingestFile(MultipartFile file, String category);

	int ingestText(String text, String source, String category);

	int ingestClasspathResource(String resourcePath, String category);
}