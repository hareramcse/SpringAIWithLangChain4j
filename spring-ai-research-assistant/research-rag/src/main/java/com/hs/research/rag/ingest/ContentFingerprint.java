package com.hs.research.rag.ingest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public final class ContentFingerprint {

	private ContentFingerprint() {}

	public static String sha256NormalizedText(String text) {
		String normalized = normalize(text);
		return sha256(normalized);
	}

	static String normalize(String text) {
		if (text == null || text.isBlank()) {
			return "";
		}
		return text.replace("\r\n", "\n").replace('\r', '\n').trim().replaceAll("\\s+", " ");
	}

	private static String sha256(String value) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
			StringBuilder sb = new StringBuilder(hash.length * 2);
			for (byte b : hash) {
				sb.append(String.format("%02x", b));
			}
			return sb.toString();
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 unavailable", e);
		}
	}
}