package com.hs.research.agents.graph;

/** Stable LangGraph {@code threadId} values for PostgreSQL checkpoints. */
public final class GraphThreadIds {

	private GraphThreadIds() {
	}

	public static String workflow(long workflowId) {
		return "workflow-" + workflowId;
	}
}