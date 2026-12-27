package com.hs.research.infra.service.impl;

import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Service;

import com.hs.research.infra.service.DegradedModeService;
import com.hs.research.infra.service.DegradedModeService.DegradationLevel;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class DegradedModeServiceImpl implements DegradedModeService {

	private final AtomicReference<DegradationLevel> currentLevel =
			new AtomicReference<>(DegradationLevel.FULL);

	private int consecutiveErrors = 0;

	@Override
	public DegradationLevel getCurrentLevel() {
		return currentLevel.get();
	}

	@Override
	public void reportSuccess() {
		consecutiveErrors = 0;
		DegradationLevel current = currentLevel.get();
		if (current != DegradationLevel.FULL) {
			DegradationLevel improved = switch (current) {
				case OFFLINE -> DegradationLevel.MINIMAL;
				case MINIMAL -> DegradationLevel.REDUCED;
				case REDUCED -> DegradationLevel.FULL;
				default -> current;
			};
			if (currentLevel.compareAndSet(current, improved)) {
				log.info("Degradation level improved: {} -> {}", current, improved);
			}
		}
	}

	@Override
	public void reportFailure(String reason) {
		consecutiveErrors++;
		log.warn("Failure reported (consecutive: {}): {}", consecutiveErrors, reason);

		DegradationLevel newLevel;
		if (consecutiveErrors >= 10) {
			newLevel = DegradationLevel.OFFLINE;
		} else if (consecutiveErrors >= 5) {
			newLevel = DegradationLevel.MINIMAL;
		} else if (consecutiveErrors >= 3) {
			newLevel = DegradationLevel.REDUCED;
		} else {
			return;
		}

		DegradationLevel current = currentLevel.get();
		if (newLevel.ordinal() > current.ordinal() && currentLevel.compareAndSet(current, newLevel)) {
			log.error("Degradation level changed: {} -> {} (reason: {})", current, newLevel, reason);
		}
	}

	@Override
	public void reportHighLatency(long latencyMs, long budgetMs) {
		if (latencyMs > budgetMs * 2) {
			reportFailure("Extreme latency: " + latencyMs + "ms (budget: " + budgetMs + "ms)");
		} else if (latencyMs > budgetMs) {
			DegradationLevel current = currentLevel.get();
			if (current == DegradationLevel.FULL) {
				currentLevel.set(DegradationLevel.REDUCED);
				log.warn("Switching to REDUCED mode due to high latency: {}ms > {}ms", latencyMs, budgetMs);
			}
		}
	}

	@Override
	public void setLevel(DegradationLevel level) {
		DegradationLevel previous = currentLevel.getAndSet(level);
		log.info("Degradation level manually set: {} -> {}", previous, level);
	}

	@Override
	public boolean shouldSkipRevision() {
		return currentLevel.get().ordinal() >= DegradationLevel.REDUCED.ordinal();
	}

	@Override
	public boolean shouldUseCacheOnly() {
		return currentLevel.get().ordinal() >= DegradationLevel.MINIMAL.ordinal();
	}

	@Override
	public boolean shouldUseStaticDefaults() {
		return currentLevel.get() == DegradationLevel.OFFLINE;
	}
}