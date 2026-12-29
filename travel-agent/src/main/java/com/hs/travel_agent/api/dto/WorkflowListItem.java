package com.hs.travel_agent.api.dto;

import com.hs.travel_agent.domain.WorkflowStage;

public record WorkflowListItem(
		String workflowId,
		String routeLabel,
		WorkflowStage stage,
		String approvalStatus,
		long createdAtEpochMs) {
}