package com.hs.travel_agent.workflow;

import java.util.HashMap;
import java.util.Map;

import com.hs.travel_agent.domain.HitlDecision;
import com.hs.travel_agent.domain.HitlStage;
import com.hs.travel_agent.domain.WorkflowStage;

final class WorkflowPatches {

	private WorkflowPatches() {
	}

	static Map<String, Object> empty() {
		return Map.of();
	}

	static Map<String, Object> of(String key, Object value) {
		return Map.of(key, value);
	}

	static HashMap<String, Object> patch() {
		return new HashMap<>();
	}

	static Map<String, Object> stage(WorkflowStage stage) {
		return of(TravelWorkflowState.STAGE, stage);
	}

	static Map<String, Object> failed(String message) {
		var m = patch();
		m.put(TravelWorkflowState.STAGE, WorkflowStage.FAILED);
		m.put(TravelWorkflowState.ERROR_MESSAGE, message);
		m.put(TravelWorkflowState.PENDING_HITL, null);
		return m;
	}

	static Map<String, Object> awaitingHitl(WorkflowStage stage, HitlStage hitl, HitlDecision approvalReset) {
		var m = patch();
		m.put(TravelWorkflowState.STAGE, stage);
		m.put(TravelWorkflowState.PENDING_HITL, hitl);
		if (approvalReset != null) {
			m.put(hitl.approvalStateKey(), approvalReset);
		}
		return m;
	}

	static Map<String, Object> afterHitlApproved(WorkflowStage stage) {
		var m = patch();
		m.put(TravelWorkflowState.STAGE, stage);
		m.put(TravelWorkflowState.PENDING_HITL, null);
		return m;
	}

	/** Shared HITL gate logic after user approve/reject. */
	static Map<String, Object> hitlDecision(
			HitlDecision decision,
			boolean selectionPresent,
			String missingSelectionMessage,
			WorkflowStage approvedStage,
			WorkflowStage rejectedStage,
			String selectedStateKey,
			String approvalStateKey) {
		return switch (decision) {
			case APPROVED -> selectionPresent
					? afterHitlApproved(approvedStage)
					: failed(missingSelectionMessage);
			case REJECTED -> {
				var m = patch();
				m.put(selectedStateKey, null);
				m.put(approvalStateKey, HitlDecision.PENDING);
				m.put(TravelWorkflowState.STAGE, rejectedStage);
				yield m;
			}
			case PENDING -> empty();
		};
	}

	static String routeHitl(HitlDecision decision, WorkflowStage stage, String onApprove, String onReject) {
		if (stage == WorkflowStage.FAILED) {
			return "failed";
		}
		if (stage == WorkflowStage.CANCELLED) {
			return "cancelled";
		}
		return switch (decision) {
			case APPROVED -> onApprove;
			case REJECTED -> onReject;
			case PENDING -> "failed";
		};
	}
}