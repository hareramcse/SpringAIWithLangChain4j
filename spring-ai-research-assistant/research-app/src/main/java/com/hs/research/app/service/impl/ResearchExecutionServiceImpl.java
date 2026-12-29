package com.hs.research.app.service.impl;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.hs.research.agents.service.OrchestratorService;
import com.hs.research.agents.service.OrchestratorService.OrchestratorResult;
import com.hs.research.app.service.ResearchAnswerEvaluator;
import com.hs.research.app.service.ResearchExecutionService;
import com.hs.research.common.dto.CachedResearchPayload;
import com.hs.research.common.dto.ResearchResponse;
import com.hs.research.common.dto.ResearchResponse.EvalScores;
import com.hs.research.common.dto.ResearchRunOptions;
import com.hs.research.common.observability.CostTracker;
import com.hs.research.common.observability.CostTracker.RunUsage;
import com.hs.research.common.observability.CostTracker.UsageSnapshot;
import com.hs.research.common.progress.PipelineProgressCallback;
import com.hs.research.infra.routing.ModelRouter;
import com.hs.research.infra.service.SemanticCacheService;
import com.hs.research.safety.guardrails.GuardrailChain;
import com.hs.research.safety.guardrails.GuardrailChain.InputGuardrailResult;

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
	private final CostTracker costTracker;
	private final ResearchAnswerEvaluator answerEvaluator;
	private final PipelineProgressCallback progress;

	@Value("${app.cache.enabled}")
	private boolean semanticCacheEnabled;

	@Override
	@Observed(name = "research.execute", contextualName = "research-pipeline")
	public ResearchResponse execute(ResearchRunOptions options) {
		String question = options.question();
		boolean skipCache = options.skipCache();
		String uploadedFilename = options.uploadedFilename();
		Integer chunksIngested = options.chunksIngested();
		String runId = options.runId();
		String graphThreadId = options.graphThreadId();
		boolean resumeGraph = options.resumeGraph();

		UsageSnapshot usageBefore = costTracker.snapshot();
		notify(runId, "GUARDRAILS");

		InputGuardrailResult guardrailResult = guardrailChain.processInput(question);
		if (guardrailResult.blocked()) {
			log.warn("guardrails blocked: {}", guardrailResult.blockReason().reason());
			return blocked(guardrailResult.blockReason().reason(), usageBefore);
		}
		String safeQuestion = guardrailResult.processedInput();

		boolean useSemanticCache = semanticCacheEnabled && !skipCache && !resumeGraph;
		if (useSemanticCache) {
			Optional<ResearchResponse> cached = lookupSemanticCache(
					runId, safeQuestion, usageBefore, uploadedFilename, chunksIngested);
			if (cached.isPresent()) {
				return cached.get();
			}
		}

		String selectedModel = modelRouter.getRoutedModelName(safeQuestion);
		double complexity = modelRouter.scoreComplexity(safeQuestion);
		log.debug("model={} complexity={}", selectedModel, String.format("%.2f", complexity));

		OrchestratorResult result = orchestratorService.execute(
				safeQuestion, runId, graphThreadId, resumeGraph);

		if (result.report() != null) {
			notify(runId, "OUTPUT_CHECK");
			var outputCheck = guardrailChain.processOutput(result.report());
			if (outputCheck.blocked()) {
				log.warn("Output blocked by content moderation: {}", outputCheck.reason());
				RunUsage usage = CostTracker.delta(usageBefore, costTracker.snapshot());
				return new ResearchResponse(
						"MODERATED", null, null, null,
						"Response was flagged by content moderation.",
						buildMetadata("FULL_PIPELINE", "miss", selectedModel,
								result.metadata().totalAgentCalls(),
								result.metadata().durationMs(), usage, null, null),
						null, null);
			}
		}

		if (useSemanticCache && result.report() != null && !"NO_DATA".equals(result.status())) {
			cacheService.store(safeQuestion, CachedResearchPayload.fromPipeline(
					result.report(), result.researchBrief(), result.review()));
		}

		RunUsage usage = CostTracker.delta(usageBefore, costTracker.snapshot());
		EvalScores eval = scoreIfPossible(safeQuestion, result.report());
		eval = notifyEval(runId, eval);

		return new ResearchResponse(
				result.status(),
				result.report(),
				result.review(),
				result.researchBrief(),
				null,
				buildMetadata("FULL_PIPELINE", "miss", selectedModel,
						result.metadata().totalAgentCalls(),
						result.metadata().durationMs(),
						usage,
						uploadedFilename,
						chunksIngested),
				result.approvalPipelineId(),
				eval);
	}

	private Optional<ResearchResponse> lookupSemanticCache(
			String runId,
			String safeQuestion,
			UsageSnapshot usageBefore,
			String uploadedFilename,
			Integer chunksIngested) {
		notify(runId, "CACHE");
		Optional<CachedResearchPayload> cached = cacheService.lookup(safeQuestion);
		if (cached.isEmpty()) {
			return Optional.empty();
		}
		log.info("cache hit");
		CachedResearchPayload hit = cached.get();
		RunUsage usage = CostTracker.delta(usageBefore, costTracker.snapshot());
		String model = modelRouter.getRoutedModelName(safeQuestion);
		EvalScores eval = notifyEval(runId, scoreIfPossible(safeQuestion, hit.report()));
		return Optional.of(new ResearchResponse(
				"CACHED",
				hit.report(),
				hit.review(),
				hit.researchBrief(),
				null,
				buildMetadata("CACHE_HIT", "hit", model, 0, 0, usage, uploadedFilename, chunksIngested),
				null,
				eval));
	}

	private EvalScores scoreIfPossible(String question, String report) {
		if (report == null || report.isBlank()) {
			return null;
		}
		try {
			return answerEvaluator.score(question, report);
		} catch (Exception e) {
			log.warn("Post-run eval failed: {}", e.getMessage());
			return null;
		}
	}

	private EvalScores notifyEval(String runId, EvalScores eval) {
		notify(runId, "EVAL");
		return eval;
	}

	private ResearchResponse blocked(String reason, UsageSnapshot usageBefore) {
		RunUsage usage = CostTracker.delta(usageBefore, costTracker.snapshot());
		return new ResearchResponse(
				"BLOCKED", null, null, null, reason,
				buildMetadata("FULL_PIPELINE", "n/a", null, 0, 0, usage, null, null),
				null, null);
	}

	private void notify(String runId, String phase) {
		if (runId != null && !runId.isBlank()) {
			progress.onPhase(runId, phase);
		}
	}

	private static ResearchResponse.Metadata buildMetadata(
			String responseSource,
			String cacheStatus,
			String modelUsed,
			int agentCalls,
			long durationMs,
			RunUsage usage,
			String uploadedFilename,
			Integer chunksIngested) {
		int calls = agentCalls;
		String model = modelUsed != null ? modelUsed : "—";
		if (uploadedFilename != null && chunksIngested != null) {
			return ResearchResponse.Metadata.withUpload(
					responseSource, cacheStatus, model, calls, durationMs,
					usage.inputTokens(), usage.outputTokens(), usage.costUsd(),
					uploadedFilename, chunksIngested);
		}
		return new ResearchResponse.Metadata(
				responseSource, cacheStatus, model, calls, durationMs,
				usage.inputTokens(), usage.outputTokens(), usage.costUsd());
	}
}