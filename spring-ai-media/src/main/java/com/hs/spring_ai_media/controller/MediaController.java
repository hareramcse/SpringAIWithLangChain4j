package com.hs.spring_ai_media.controller;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.hs.spring_ai_media.service.MediaService;

@RestController
public class MediaController {

	private final MediaService mediaService;

	public MediaController(MediaService mediaService) {
		this.mediaService = mediaService;
	}

	@PostMapping("/transcript")
	public String speechToText(@RequestParam("audioFile") MultipartFile audioFile) {
		return mediaService.transcribe(audioFile.getResource(), audioFile.getContentType());
	}

	@PostMapping(value = "/convertTextToAudio", produces = "audio/mpeg")
	public ResponseEntity<ByteArrayResource> convertTextToAudio(@RequestParam("textFile") MultipartFile textFile) {
		byte[] audioBytes = mediaService.textToSpeech(textFile.getResource());
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=output.mp3")
				.contentLength(audioBytes.length)
				.body(new ByteArrayResource(audioBytes));
	}

}