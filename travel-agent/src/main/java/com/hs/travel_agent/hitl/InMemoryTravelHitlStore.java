package com.hs.travel_agent.hitl;

import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.hs.travel_agent.api.dto.WorkflowListItem;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.hs.travel_agent.domain.HitlStage;
import com.hs.travel_agent.domain.WorkflowStage;

@Repository
@ConditionalOnProperty(name = "app.hitl.store", havingValue = "memory")
public class InMemoryTravelHitlStore implements TravelHitlStore {

	private final Map<String, Entry> store = new ConcurrentHashMap<>();

	private record Entry(PendingHitl pending, long createdAtEpochMs) {
	}

	@Override
	public void savePending(String workflowId, String graphThreadId, HitlStage stage, String payloadJson) {
		store.put(workflowId, new Entry(
				new PendingHitl(workflowId, graphThreadId, stage, "PENDING", payloadJson),
				System.currentTimeMillis()));
	}

	@Override
	public void markDecided(String workflowId, boolean approved) {
		store.computeIfPresent(workflowId, (id, entry) -> new Entry(
				new PendingHitl(
						id,
						entry.pending().graphThreadId(),
						entry.pending().stage(),
						approved ? "APPROVED" : "REJECTED",
						entry.pending().payloadJson()),
				entry.createdAtEpochMs()));
	}

	@Override
	public void recordFinished(String workflowId, String contextJson, WorkflowStage terminalStage) {
		String status = terminalStage == WorkflowStage.COMPLETED ? "APPROVED" : "REJECTED";
		store.computeIfPresent(workflowId, (id, entry) -> new Entry(
				new PendingHitl(
						id,
						entry.pending().graphThreadId(),
						entry.pending().stage(),
						status,
						contextJson),
				entry.createdAtEpochMs()));
	}

	@Override
	public java.util.List<WorkflowListItem> listRecent(int limit) {
		return store.values().stream()
				.sorted(Comparator.comparingLong(Entry::createdAtEpochMs).reversed())
				.limit(Math.max(1, limit))
				.map(e -> toListItem(e.pending(), e.createdAtEpochMs()))
				.toList();
	}

	private static WorkflowListItem toListItem(PendingHitl p, long createdAt) {
		var parsed = HitlPayloadSupport.parse(p.payloadJson());
		return new WorkflowListItem(p.workflowId(), parsed.route(), parsed.stage(), p.status(), createdAt);
	}
}