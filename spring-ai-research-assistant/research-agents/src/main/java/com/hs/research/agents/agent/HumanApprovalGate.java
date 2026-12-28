package com.hs.research.agents.agent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/** Human-in-the-loop queue; uses {@link HumanApprovalStore} when available. */
@Slf4j
@Service
public class HumanApprovalGate {

	private final Map<String, PendingApproval> memory = new ConcurrentHashMap<>();
	private final HumanApprovalStore store;

	public HumanApprovalGate(@Autowired(required = false) HumanApprovalStore store) {
		this.store = store;
	}

	public String submitForApproval(String question, String report, String review,
			double reviewScore, String reason, String graphThreadId) {
		String pipelineId = UUID.randomUUID().toString().substring(0, 12);
		PendingApproval pending = new PendingApproval(
				pipelineId,
				graphThreadId,
				question,
				report,
				review,
				reviewScore,
				reason,
				ApprovalStatus.PENDING,
				null,
				System.currentTimeMillis());
		persist(pending);
		log.info("HITL queued pipelineId={} thread={}", pipelineId, graphThreadId != null ? graphThreadId : "—");
		return pipelineId;
	}

	public PendingApproval decide(String pipelineId, boolean approved, String feedback) {
		PendingApproval pending = getStatus(pipelineId);
		if (pending == null) {
			return null;
		}
		PendingApproval updated = new PendingApproval(
				pending.pipelineId(),
				pending.graphThreadId(),
				pending.question(),
				pending.report(),
				pending.review(),
				pending.reviewScore(),
				pending.reason(),
				approved ? ApprovalStatus.APPROVED : ApprovalStatus.REJECTED,
				feedback,
				pending.createdAt());
		persist(updated);
		String fb = feedback != null && !feedback.isBlank()
				? feedback.trim().substring(0, Math.min(80, feedback.trim().length())) : "—";
		log.info("HITL decision pipelineId={} status={} feedback='{}'", pipelineId, updated.status(), fb);
		return updated;
	}

	public PendingApproval getStatus(String pipelineId) {
		if (store != null) {
			PendingApproval fromDb = store.find(pipelineId);
			if (fromDb != null) {
				return fromDb;
			}
		}
		return memory.get(pipelineId);
	}

	public Map<String, PendingApproval> getAllPending() {
		if (store != null) {
			Map<String, PendingApproval> map = new LinkedHashMap<>();
			for (PendingApproval p : store.listPending()) {
				map.put(p.pipelineId(), p);
			}
			return map;
		}
		return memory.entrySet().stream()
				.filter(e -> e.getValue().status() == ApprovalStatus.PENDING)
				.collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
	}

	private void persist(PendingApproval approval) {
		if (store != null) {
			if (store.find(approval.pipelineId()) == null) {
				store.save(approval, approval.graphThreadId());
			} else {
				store.update(approval);
			}
			return;
		}
		memory.put(approval.pipelineId(), approval);
	}

	public enum ApprovalStatus {
		PENDING, APPROVED, REJECTED
	}

	public record PendingApproval(
			String pipelineId,
			String graphThreadId,
			String question,
			String report,
			String review,
			double reviewScore,
			String reason,
			ApprovalStatus status,
			String humanFeedback,
			long createdAt) {}
}