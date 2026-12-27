package com.hs.research.infra.service;

import java.util.Optional;

public interface SemanticCacheService {

	Optional<String> lookup(String query);

	void store(String query, String response);

	CacheStats getStats();

	void clearStats();

	record CacheStats(long hits, long misses, boolean enabled) {
		public double hitRate() {
			long total = hits + misses;
			return total == 0 ? 0.0 : (double) hits / total;
		}
	}
}