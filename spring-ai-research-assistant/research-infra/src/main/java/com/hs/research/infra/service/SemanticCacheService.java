package com.hs.research.infra.service;

import java.util.Optional;

import com.hs.research.common.dto.CachedResearchPayload;

public interface SemanticCacheService {

	Optional<CachedResearchPayload> lookup(String query);

	void store(String query, CachedResearchPayload payload);

	CacheStats getStats();

	void clearStats();

	record CacheStats(long hits, long misses, boolean enabled) {
		public double hitRate() {
			long total = hits + misses;
			return total == 0 ? 0.0 : (double) hits / total;
		}
	}
}