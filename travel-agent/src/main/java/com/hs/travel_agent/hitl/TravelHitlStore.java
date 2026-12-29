package com.hs.travel_agent.hitl;

import java.util.List;
import java.util.Optional;

import com.hs.travel_agent.api.dto.WorkflowListItem;
import com.hs.travel_agent.domain.HitlStage;
import com.hs.travel_agent.domain.WorkflowStage;

public interface TravelHitlStore {

	void savePending(String workflowId, String graphThreadId, HitlStage stage, String payloadJson);

	Optional<PendingHitl> findPending(String workflowId);

	void markDecided(String workflowId, boolean approved);

	/** Updates route/stage label after the workflow reaches a terminal graph state. */
	void recordFinished(String workflowId, String contextJson, WorkflowStage terminalStage);

	List<WorkflowListItem> listRecent(int limit);

	record PendingHitl(
			String workflowId,
			String graphThreadId,
			HitlStage stage,
			String status,
			String payloadJson) {
	}
}