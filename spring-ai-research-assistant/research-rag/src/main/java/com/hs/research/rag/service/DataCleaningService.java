package com.hs.research.rag.service;

public interface DataCleaningService {

	CleaningResult clean(String rawText);

	QualityAssessment assessQuality(String text);

	String computeHash(String text);

	record CleaningResult(
			String cleanedText, String contentHash,
			QualityAssessment quality, int originalLength, int cleanedLength
	) {}

	record QualityAssessment(double score, String grade, String issue) {}
}