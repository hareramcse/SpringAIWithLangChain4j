package com.hs.research.agents.tools;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.langchain4j.data.segment.TextSegment;

/** Stable chunk ids and parsing for evidence-bound agent tools. */
public final class ChunkEvidenceUtil {

	private static final Pattern CHUNK_MARKER = Pattern.compile("\\[chunk:([a-f0-9]+)]");

	private ChunkEvidenceUtil() {}

	public static String chunkId(TextSegment segment) {
		String source = segment.metadata().getString("source");
		String key = (source != null ? source : "") + "|" + segment.text();
		return Integer.toHexString(key.hashCode());
	}

	public static String markSegment(TextSegment segment) {
		String source = segment.metadata().getString("source");
		String src = source != null ? " source=" + source : "";
		return "[chunk:" + chunkId(segment) + "]" + src + "\n" + segment.text();
	}

	public static Map<String, String> parseMarkedContext(String markedContext) {
		Map<String, String> map = new LinkedHashMap<>();
		if (markedContext == null || markedContext.isBlank()) {
			return map;
		}
		String[] blocks = markedContext.split("\n\n---\n\n");
		for (String block : blocks) {
			Matcher m = CHUNK_MARKER.matcher(block);
			if (m.find()) {
				map.put(m.group(1), block.trim());
			}
		}
		return map;
	}
}