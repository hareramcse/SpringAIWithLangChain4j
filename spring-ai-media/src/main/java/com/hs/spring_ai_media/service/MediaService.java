package com.hs.spring_ai_media.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import dev.langchain4j.data.audio.Audio;
import dev.langchain4j.model.audio.AudioTranscriptionModel;

@Service
public class MediaService {

	private static final String TTS_MODEL = "tts-1";
	private static final String TTS_VOICE = "alloy";

	private final AudioTranscriptionModel transcriptionModel;
	private final RestClient openAiRestClient;

	public MediaService(AudioTranscriptionModel transcriptionModel, RestClient openAiRestClient) {
		this.transcriptionModel = transcriptionModel;
		this.openAiRestClient = openAiRestClient;
	}

	public String transcribe(Resource audio, String mimeType) {
		byte[] audioBytes = readBytes(audio);
		String resolvedMimeType = (mimeType == null || mimeType.isBlank()) ? "application/octet-stream" : mimeType;

		Audio request = Audio.builder()
				.binaryData(audioBytes)
				.mimeType(resolvedMimeType)
				.build();

		return transcriptionModel.transcribeToText(request);
	}

	public byte[] textToSpeech(Resource textFile) {
		String text = new String(readBytes(textFile), StandardCharsets.UTF_8);

		return openAiRestClient.post()
				.uri("/audio/speech")
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of(
						"model", TTS_MODEL,
						"input", text,
						"voice", TTS_VOICE,
						"response_format", "mp3"))
				.retrieve()
				.body(byte[].class);
	}

	private static byte[] readBytes(Resource resource) {
		try (InputStream input = resource.getInputStream()) {
			return input.readAllBytes();
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to read resource", e);
		}
	}

}