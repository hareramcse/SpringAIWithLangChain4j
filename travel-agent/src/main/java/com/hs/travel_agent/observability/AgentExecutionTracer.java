package com.hs.travel_agent.observability;

import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

@Component
public class AgentExecutionTracer {

	private static final Logger log = LoggerFactory.getLogger(AgentExecutionTracer.class);

	private final MeterRegistry meterRegistry;

	public AgentExecutionTracer(MeterRegistry meterRegistry) {
		this.meterRegistry = meterRegistry;
	}

	public <T> T trace(String agentName, String workflowId, Supplier<T> action) {
		MDC.put("workflowId", workflowId != null ? workflowId : "");
		MDC.put("agentName", agentName);
		long start = System.currentTimeMillis();
		try {
			T result = action.get();
			record(agentName, workflowId, start, false);
			return result;
		} catch (RuntimeException ex) {
			record(agentName, workflowId, start, true);
			log.warn("Agent {} failed for workflow {}: {}", agentName, workflowId, ex.getMessage());
			throw ex;
		} finally {
			MDC.remove("workflowId");
			MDC.remove("agentName");
		}
	}

	private void record(String agentName, String workflowId, long startMs, boolean error) {
		long duration = System.currentTimeMillis() - startMs;
		Timer.builder("travel.agent.execution")
				.tag("agent", agentName)
				.tag("error", String.valueOf(error))
				.register(meterRegistry)
				.record(java.time.Duration.ofMillis(duration));
		log.info("agent={} workflowId={} durationMs={} error={}", agentName, workflowId, duration, error);
	}
}