package com.hs.research.common.progress;

/** Publishes pipeline / LangGraph progress for SSE subscribers (optional bean in research-app). */
public interface RunEventPublisher {

	void publishPhase(String runId, String phase, String phaseLabel);

	void publishGraphNode(String runId, String graphNode);

	void publishTerminal(String runId, String kind, String message);

	RunEventPublisher NOOP = new RunEventPublisher() {
		@Override
		public void publishPhase(String runId, String phase, String phaseLabel) {}

		@Override
		public void publishGraphNode(String runId, String graphNode) {}

		@Override
		public void publishTerminal(String runId, String kind, String message) {}
	};
}