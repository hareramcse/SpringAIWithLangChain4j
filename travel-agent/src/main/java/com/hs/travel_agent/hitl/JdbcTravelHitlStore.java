package com.hs.travel_agent.hitl;

import java.util.List;

import com.hs.travel_agent.api.dto.WorkflowListItem;
import com.hs.travel_agent.domain.WorkflowStage;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.hs.travel_agent.domain.HitlStage;

@Repository
@ConditionalOnProperty(name = "app.hitl.store", havingValue = "jdbc", matchIfMissing = true)
public class JdbcTravelHitlStore implements TravelHitlStore {

	private final JdbcTemplate jdbc;

	public JdbcTravelHitlStore(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void savePending(String workflowId, String graphThreadId, HitlStage stage, String payloadJson) {
		jdbc.update("""
				INSERT INTO travel_workflow_approval_requests (
				  workflow_id, langgraph_thread_id, approval_stage, approval_status, context_json, created_at_epoch_ms)
				VALUES (?, ?, ?, 'PENDING', ?, ?)
				ON CONFLICT (workflow_id) DO UPDATE SET
				  langgraph_thread_id = EXCLUDED.langgraph_thread_id,
				  approval_stage = EXCLUDED.approval_stage,
				  approval_status = 'PENDING',
				  context_json = EXCLUDED.context_json,
				  decided_at_epoch_ms = NULL
				""",
				workflowId,
				graphThreadId,
				stage.name(),
				payloadJson,
				System.currentTimeMillis());
	}

	@Override
	public void markDecided(String workflowId, boolean approved) {
		jdbc.update("""
				UPDATE travel_workflow_approval_requests
				SET approval_status = ?, decided_at_epoch_ms = ?
				WHERE workflow_id = ?
				""",
				approved ? "APPROVED" : "REJECTED",
				System.currentTimeMillis(),
				workflowId);
	}

	@Override
	public void recordFinished(String workflowId, String contextJson, WorkflowStage terminalStage) {
		String status = terminalStage == WorkflowStage.COMPLETED ? "APPROVED" : "REJECTED";
		jdbc.update("""
				UPDATE travel_workflow_approval_requests
				SET context_json = ?, approval_status = ?, decided_at_epoch_ms = ?
				WHERE workflow_id = ?
				""",
				contextJson,
				status,
				System.currentTimeMillis(),
				workflowId);
	}

	@Override
	public List<WorkflowListItem> listRecent(int limit) {
		return jdbc.query("""
				SELECT workflow_id, context_json, approval_status, created_at_epoch_ms
				FROM travel_workflow_approval_requests
				ORDER BY created_at_epoch_ms DESC
				LIMIT ?
				""",
				(rs, rowNum) -> {
					var parsed = HitlPayloadSupport.parse(rs.getString(2));
					return new WorkflowListItem(
							rs.getString(1),
							parsed.route(),
							parsed.stage(),
							rs.getString(3),
							rs.getLong(4));
				},
				Math.max(1, limit));
	}
}