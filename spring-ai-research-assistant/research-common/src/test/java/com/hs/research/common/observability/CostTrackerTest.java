package com.hs.research.common.observability;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CostTrackerTest {

	@Test
	void normalizeModelNameStripsDateSuffix() {
		assertThat(CostTracker.normalizeModelName("gpt-4o-mini-2024-07-18")).isEqualTo("gpt-4o-mini");
		assertThat(CostTracker.normalizeModelName("gpt-4o")).isEqualTo("gpt-4o");
	}

	@Test
	void estimateCostUsdUsesPublishedRates() {
		double cost = CostTracker.estimateCostUsd("gpt-4o-mini", 1_000_000, 1_000_000);
		assertThat(cost).isCloseTo(0.15 + 0.60, within(0.001));
	}

	@Test
	void deltaSubtractsSnapshots() {
		var before = new CostTracker.UsageSnapshot(100, 50, 2, 0.01);
		var after = new CostTracker.UsageSnapshot(250, 80, 5, 0.05);
		CostTracker.RunUsage delta = CostTracker.delta(before, after);
		assertThat(delta.inputTokens()).isEqualTo(150);
		assertThat(delta.outputTokens()).isEqualTo(30);
		assertThat(delta.callCount()).isEqualTo(3);
		assertThat(delta.costUsd()).isCloseTo(0.04, within(0.0001));
	}

	private static org.assertj.core.data.Offset<Double> within(double offset) {
		return org.assertj.core.data.Offset.offset(offset);
	}
}