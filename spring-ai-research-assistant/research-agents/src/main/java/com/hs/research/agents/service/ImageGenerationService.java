package com.hs.research.agents.service;

public interface ImageGenerationService {

	ImageResult generateImage(String prompt);

	ImageResult generateResearchIllustration(String topic);

	record ImageResult(String url, String base64Data, String revisedPrompt) {}
}