package com.hs.travel_agent.hitl;

import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.hs.travel_agent.config.DataSourceSupport;
import com.hs.travel_agent.domain.HitlStage;
import com.hs.travel_agent.domain.WorkflowStage;

@Repository
public class JdbcTravelHitlStore implements TravelHitlStore {

	private final JdbcTemplate jdbc;
	private final boolean postgres;

	public JdbcTravelHitlStore(JdbcTemplate jdbc, DataSource dataSource) {
		this.jdbc = jdbc;
		this.postgres = DataSourceSupport.isPostgreSql(dataSource);
	}

	@Override
	public void savePending(String workflowId, String graphThreadId, HitlStage stage, String payloadJson) {
		long now = System.currentTimeMillis();
		if (postgres) {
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
					now);
			return;
		}
		jdbc.update("DELETE FROM travel_workflow_approval_requests WHERE workflow_id = ?", workflowId);
		jdbc.update("""
				INSERT INTO travel_workflow_approval_requests (
				  workflow_id, langgraph_thread_id, approval_stage, approval_status, context_json, created_at_epoch_ms)
				VALUES (?, ?, ?, 'PENDING', ?, ?)
				""",
				workflowId,
				graphThreadId,
				stage.name(),
				payloadJson,
				now);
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
}