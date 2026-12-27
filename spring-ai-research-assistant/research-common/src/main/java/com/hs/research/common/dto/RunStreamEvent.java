package com.hs.research.common.dto;

import java.time.Instant;

/**
 * Server-sent event payload for {@code GET /api/research/runs/{runId}/events}.
 *
 * @param type         phase | graph_node | terminal
 * @param runId        async run id
 * @param phase        agent phase (when type is phase or terminal)
 * @param phaseLabel   human label
 * @param graphNode    LangGraph node id (when type is graph_node)
 * @param terminalKind complete | awaiting_approval | failed
 * @param message      optional detail
 * @param at           event time
 */
public record RunStreamEvent(
		String type,
		String runId,
		String phase,
		String phaseLabel,
		String graphNode,
		String terminalKind,
		String message,
		Instant at) {

	public static RunStreamEvent phase(String runId, String phase, String phaseLabel) {
		return new RunStreamEvent("phase", runId, phase, phaseLabel, null, null, null, Instant.now());
	}

	public static RunStreamEvent graphNode(String runId, String graphNode) {
		return new RunStreamEvent("graph_node", runId, null, null, graphNode, null, null, Instant.now());
	}

	public static RunStreamEvent terminal(String runId, String kind, String phase, String message) {
		return new RunStreamEvent("terminal", runId, phase, null, null, kind, message, Instant.now());
	}
}