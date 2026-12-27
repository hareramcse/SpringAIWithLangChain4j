package com.hs.research.agents.service.impl;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.hs.research.agents.service.ImageGenerationService;

import dev.langchain4j.data.image.Image;
import dev.langchain4j.model.image.ImageModel;
import dev.langchain4j.model.openai.OpenAiImageModel;
import dev.langchain4j.model.output.Response;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ImageGenerationServiceImpl implements ImageGenerationService {

	private final ImageModel imageModel;

	public ImageGenerationServiceImpl(
			@Value("${langchain4j.open-ai.chat-model.api-key}") String apiKey) {
		this.imageModel = OpenAiImageModel.builder()
				.apiKey(apiKey)
				.modelName("dall-e-2")
				.size("512x512")
				.build();
	}

	@Override
	public ImageResult generateImage(String prompt) {
		log.info("Generating image for prompt: '{}'", truncate(prompt, 80));
		Response<Image> response = imageModel.generate(prompt);
		Image image = response.content();

		String imageUrl = image.url() != null ? image.url().toString() : null;
		String revisedPrompt = image.revisedPrompt();

		log.info("Image generated: url={}", imageUrl != null ? "yes" : "base64");
		return new ImageResult(imageUrl, image.base64Data(), revisedPrompt);
	}

	@Override
	public ImageResult generateResearchIllustration(String topic) {
		String enhancedPrompt = "A clean, professional diagram or illustration about: "
				+ topic + ". Minimalist style, suitable for a research report.";
		return generateImage(enhancedPrompt);
	}

	private String truncate(String text, int maxLength) {
		return text.length() <= maxLength ? text : text.substring(0, maxLength) + "...";
	}
}