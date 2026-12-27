package com.hs.research.common.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Full research artifacts stored in the semantic cache (not report-only). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CachedResearchPayload(
		String report,
		String researchBrief,
		String review) {

	private static final String LEGACY_NOTE = """
			This answer was served from the semantic cache. Re-run with "Fresh run" to regenerate \
			the research brief and reviewer output for this question.""";

	public static CachedResearchPayload fromPipeline(String report, String researchBrief, String review) {
		return new CachedResearchPayload(report, researchBrief, review);
	}

	/** Older cache rows that only stored the final report. */
	public static CachedResearchPayload legacyReportOnly(String report) {
		return new CachedResearchPayload(report, LEGACY_NOTE, LEGACY_NOTE);
	}
}