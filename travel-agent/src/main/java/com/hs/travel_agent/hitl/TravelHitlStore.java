package com.hs.travel_agent.hitl;

import java.util.List;
import java.util.Optional;

import com.hs.travel_agent.api.dto.WorkflowListItem;
import com.hs.travel_agent.domain.HitlStage;

public interface TravelHitlStore {

	void savePending(String workflowId, String graphThreadId, HitlStage stage, String payloadJson);

	Optional<PendingHitl> findPending(String workflowId);

	void markDecided(String workflowId, boolean approved);

	List<WorkflowListItem> listRecent(int limit);

	record PendingHitl(
			String workflowId,
			String graphThreadId,
			HitlStage stage,
			String status,
			String payloadJson) {
	}
}