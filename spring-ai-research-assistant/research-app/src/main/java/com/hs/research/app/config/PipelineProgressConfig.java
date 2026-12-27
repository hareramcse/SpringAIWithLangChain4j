package com.hs.research.app.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import com.hs.research.app.service.ResearchRunRegistry;
import com.hs.research.app.service.WorkflowAgentAuditBridge;
import com.hs.research.common.progress.PipelineProgressCallback;
import com.hs.research.common.progress.RunEventPublisher;

@Configuration
public class PipelineProgressConfig {

	@Bean
	@Primary
	public PipelineProgressCallback pipelineProgressCallback(
			ResearchRunRegistry researchRunRegistry,
			WorkflowAgentAuditBridge workflowAgentAuditBridge,
			RunEventPublisher runEventPublisher) {
		return (runId, phase) -> {
			researchRunRegistry.onPhase(runId, phase);
			workflowAgentAuditBridge.onPhase(runId, phase);
			runEventPublisher.publishPhase(runId, phase, ResearchRunRegistry.phaseLabel(phase));
		};
	}
}