package com.hs.spring_ai_rag.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.parser.apache.tika.ApacheTikaDocumentParser;

@Service
public class DocumentLoader {

	private static final Logger log = LoggerFactory.getLogger(DocumentLoader.class);

	private static final ObjectMapper JSON = new ObjectMapper();

	private final Resource jsonResource;
	private final Resource pdfResource;

	public DocumentLoader(
			@Value("classpath:static/sample_data.json") Resource jsonResource,
			@Value("classpath:static/cricket_rules.pdf") Resource pdfResource) {
		this.jsonResource = jsonResource;
		this.pdfResource = pdfResource;
	}

	public List<Document> loadFromJson() {
		log.info("Loading JSON knowledge file");
		try {
			String jsonContent = jsonResource.getContentAsString(StandardCharsets.UTF_8);
			JsonNode rootNode = JSON.readTree(jsonContent);
			List<Document> documents = new ArrayList<>();

			if (rootNode.isArray()) {
				for (JsonNode node : rootNode) {
					JsonNode projectNode = node.get("project");
					documents.add(Document.from(projectNode != null ? projectNode.toString() : node.toString()));
				}
			}
			else {
				documents.add(Document.from(jsonContent));
			}
			return documents;
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to load JSON knowledge file", e);
		}
	}

	public List<Document> loadFromPdf() {
		log.info("Loading PDF knowledge file");
		try (InputStream input = pdfResource.getInputStream()) {
			ApacheTikaDocumentParser parser = new ApacheTikaDocumentParser();
			return List.of(parser.parse(input));
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to load PDF knowledge file", e);
		}
	}

}