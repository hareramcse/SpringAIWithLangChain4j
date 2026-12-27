package com.hs.research.agents.agent;

import java.util.List;

import com.hs.research.agents.agent.HumanApprovalGate.PendingApproval;

/** Durable store for human-in-the-loop approval queue (optional; in-memory fallback). */
public interface HumanApprovalStore {

	void save(PendingApproval approval, String graphThreadId);

	PendingApproval find(String pipelineId);

	void update(PendingApproval approval);

	List<PendingApproval> listPending();
}