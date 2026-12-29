package com.hs.travel_agent.provider.weather;

public final class WeatherApiKeys {

	private WeatherApiKeys() {
	}

	public static String normalize(String raw) {
		if (raw == null) {
			return "";
		}
		String key = raw.trim();
		if (key.length() >= 2) {
			char first = key.charAt(0);
			char last = key.charAt(key.length() - 1);
			if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
				key = key.substring(1, key.length() - 1).trim();
			}
		}
		return key;
	}

	public static String maskForLog(String key) {
		String k = normalize(key);
		if (k.isEmpty()) {
			return "(empty)";
		}
		if (k.length() <= 8) {
			return "****";
		}
		return "..." + k.substring(k.length() - 4) + " (len " + k.length() + ")";
	}
}