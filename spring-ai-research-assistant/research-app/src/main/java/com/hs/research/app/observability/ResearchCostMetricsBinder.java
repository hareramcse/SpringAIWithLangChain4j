package com.hs.research.app.observability;

import org.springframework.stereotype.Component;

import com.hs.research.common.observability.CostTracker;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

@Component
public class ResearchCostMetricsBinder implements MeterBinder {

	private final CostTracker costTracker;

	public ResearchCostMetricsBinder(CostTracker costTracker) {
		this.costTracker = costTracker;
	}

	@Override
	public void bindTo(MeterRegistry registry) {
		Gauge.builder("research.llm.tokens.input.total", costTracker,
				c -> c.snapshot().inputTokens())
				.description("Cumulative LLM input tokens (in-process)")
				.register(registry);
		Gauge.builder("research.llm.tokens.output.total", costTracker,
				c -> c.snapshot().outputTokens())
				.register(registry);
		Gauge.builder("research.llm.calls.total", costTracker,
				c -> c.snapshot().callCount())
				.register(registry);
		Gauge.builder("research.llm.cost.usd.total", costTracker,
				c -> c.snapshot().totalCostUsd())
				.description("Estimated LLM cost USD (in-process)")
				.register(registry);
	}
}