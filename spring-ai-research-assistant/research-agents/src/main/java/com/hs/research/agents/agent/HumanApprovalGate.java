package com.hs.research.agents.agent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;


import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/** In-memory HITL queue exposed via /api/approvals; replace with durable storage for multi-instance prod. */
@Slf4j
@Service
public class HumanApprovalGate {

	private final Map<String, PendingApproval> pendingApprovals = new ConcurrentHashMap<>();

	/**
	 * Submit content for human approval. Returns a pipeline ID.
	 */
	public String submitForApproval(String question, String report, String review,
									double reviewScore, String reason) {
		String pipelineId = UUID.randomUUID().toString().substring(0, 12);

		PendingApproval pending = new PendingApproval(
				pipelineId, question, report, review, reviewScore, reason,
				ApprovalStatus.PENDING, null, System.currentTimeMillis()
		);
		pendingApprovals.put(pipelineId, pending);

		log.info("Submitted for human approval: pipelineId={}, reason={}", pipelineId, reason);
		return pipelineId;
	}

	/**
	 * Human approves or rejects the pending report.
	 */
	public PendingApproval decide(String pipelineId, boolean approved, String feedback) {
		PendingApproval pending = pendingApprovals.get(pipelineId);
		if (pending == null) {
			return null;
		}

		PendingApproval updated = new PendingApproval(
				pending.pipelineId(), pending.question(), pending.report(),
				pending.review(), pending.reviewScore(), pending.reason(),
				approved ? ApprovalStatus.APPROVED : ApprovalStatus.REJECTED,
				feedback, pending.createdAt()
		);
		pendingApprovals.put(pipelineId, updated);

		log.info("Human decision for {}: {} (feedback: {})",
				pipelineId, updated.status(), feedback);
		return updated;
	}

	public PendingApproval getStatus(String pipelineId) {
		return pendingApprovals.get(pipelineId);
	}

	public Map<String, PendingApproval> getAllPending() {
		return pendingApprovals.entrySet().stream()
				.filter(e -> e.getValue().status() == ApprovalStatus.PENDING)
				.collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
	}

	public enum ApprovalStatus {
		PENDING, APPROVED, REJECTED
	}

	public record PendingApproval(
			String pipelineId,
			String question,
			String report,
			String review,
			double reviewScore,
			String reason,
			ApprovalStatus status,
			String humanFeedback,
			long createdAt
	) {}
}
