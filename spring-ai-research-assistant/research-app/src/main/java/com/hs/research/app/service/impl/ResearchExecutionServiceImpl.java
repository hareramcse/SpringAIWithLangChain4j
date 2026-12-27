package com.hs.research.app.service.impl;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.hs.research.common.dto.ResearchResponse;
import com.hs.research.safety.guardrails.GuardrailChain;
import com.hs.research.safety.guardrails.GuardrailChain.InputGuardrailResult;
import com.hs.research.infra.routing.ModelRouter;
import com.hs.research.agents.service.OrchestratorService;
import com.hs.research.agents.service.OrchestratorService.OrchestratorResult;
import com.hs.research.app.service.ResearchExecutionService;
import com.hs.research.infra.service.SemanticCacheService;
import io.micrometer.observation.annotation.Observed;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResearchExecutionServiceImpl implements ResearchExecutionService {

	private final GuardrailChain guardrailChain;
	private final SemanticCacheService cacheService;
	private final ModelRouter modelRouter;
	private final OrchestratorService orchestratorService;

	@Value("${app.rag.strict-knowledge-base-only}")
	private boolean strictKnowledgeBaseOnly;

	@Override
	@Observed(name = "research.execute", contextualName = "research-pipeline")
	public ResearchResponse execute(
			String question,
			boolean skipCache,
			String uploadedFilename,
			Integer chunksIngested) {
		log.info("Research execution for: '{}'", question);

		InputGuardrailResult guardrailResult = guardrailChain.processInput(question);
		if (guardrailResult.blocked()) {
			log.warn("Request blocked by guardrails: {}", guardrailResult.blockReason().reason());
			return new ResearchResponse("BLOCKED", null, null, null,
					guardrailResult.blockReason().reason(), null, null);
		}
		String safeQuestion = guardrailResult.processedInput();

		boolean useSemanticCache = !strictKnowledgeBaseOnly;
		if (useSemanticCache && !skipCache) {
			Optional<String> cached = cacheService.lookup(safeQuestion);
			if (cached.isPresent()) {
				log.info("Returning cached response");
				return new ResearchResponse("CACHED", cached.get(), null, null, null,
						buildMetadata("cache-hit", modelRouter.getRoutedModelName(safeQuestion), 0, 0,
								uploadedFilename, chunksIngested),
						null);
			}
		}

		String selectedModel = modelRouter.getRoutedModelName(safeQuestion);
		double complexity = modelRouter.scoreComplexity(safeQuestion);
		log.info("Model routed: {} (complexity: {})", selectedModel, String.format("%.2f", complexity));

		OrchestratorResult result = orchestratorService.execute(safeQuestion);

		if (result.report() != null) {
			var outputCheck = guardrailChain.processOutput(result.report());
			if (outputCheck.blocked()) {
				log.warn("Output blocked by content moderation: {}", outputCheck.reason());
				return new ResearchResponse("MODERATED", null, null, null,
						"Response was flagged by content moderation.", null, null);
			}
		}

		if (useSemanticCache && result.report() != null && !"NO_DATA".equals(result.status())) {
			cacheService.store(safeQuestion, result.report());
		}

		return new ResearchResponse(
				result.status(), result.report(), result.review(), result.researchBrief(), null,
				buildMetadata(selectedModel, selectedModel,
						result.metadata().totalAgentCalls(), result.metadata().durationMs(),
						uploadedFilename, chunksIngested),
				result.approvalPipelineId());
	}

	private static ResearchResponse.Metadata buildMetadata(
			String cacheStatus,
			String modelUsed,
			int agentCalls,
			long durationMs,
			String uploadedFilename,
			Integer chunksIngested) {
		if (uploadedFilename != null && chunksIngested != null) {
			return ResearchResponse.Metadata.withUpload(
					cacheStatus, modelUsed, agentCalls, durationMs, uploadedFilename, chunksIngested);
		}
		return new ResearchResponse.Metadata(cacheStatus, modelUsed, agentCalls, durationMs);
	}
}