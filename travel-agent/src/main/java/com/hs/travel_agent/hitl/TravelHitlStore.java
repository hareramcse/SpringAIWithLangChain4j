package com.hs.travel_agent.hitl;

import com.hs.travel_agent.domain.HitlStage;
import com.hs.travel_agent.domain.WorkflowStage;

public interface TravelHitlStore {

	void savePending(String workflowId, String graphThreadId, HitlStage stage, String payloadJson);

	void markDecided(String workflowId, boolean approved);

	void recordFinished(String workflowId, String contextJson, WorkflowStage terminalStage);
}