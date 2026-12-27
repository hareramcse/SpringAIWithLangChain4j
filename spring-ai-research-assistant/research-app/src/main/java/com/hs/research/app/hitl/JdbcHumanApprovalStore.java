package com.hs.research.app.hitl;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.hs.research.agents.agent.HumanApprovalGate.ApprovalStatus;
import com.hs.research.agents.agent.HumanApprovalGate.PendingApproval;
import com.hs.research.agents.agent.HumanApprovalStore;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class JdbcHumanApprovalStore implements HumanApprovalStore {

	private final JdbcTemplate jdbcTemplate;

	@PostConstruct
	void ensureTable() {
		jdbcTemplate.execute("""
				CREATE TABLE IF NOT EXISTS human_approval_requests (
				    pipeline_id VARCHAR(32) PRIMARY KEY,
				    graph_thread_id VARCHAR(128),
				    question TEXT NOT NULL,
				    report TEXT,
				    review_json TEXT,
				    review_score DOUBLE PRECISION NOT NULL,
				    reason TEXT,
				    status VARCHAR(16) NOT NULL,
				    human_feedback TEXT,
				    created_at BIGINT NOT NULL
				)
				""");
	}

	@Override
	public void save(PendingApproval approval, String graphThreadId) {
		jdbcTemplate.update("""
				INSERT INTO human_approval_requests (
				    pipeline_id, graph_thread_id, question, report, review_json,
				    review_score, reason, status, human_feedback, created_at)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				""",
				approval.pipelineId(),
				graphThreadId,
				approval.question(),
				approval.report(),
				approval.review(),
				approval.reviewScore(),
				approval.reason(),
				approval.status().name(),
				approval.humanFeedback(),
				approval.createdAt());
	}

	@Override
	public PendingApproval find(String pipelineId) {
		List<PendingApproval> rows = jdbcTemplate.query(
				"""
						SELECT pipeline_id, graph_thread_id, question, report, review_json,
						       review_score, reason, status, human_feedback, created_at
						FROM human_approval_requests WHERE pipeline_id = ?
						""",
				(rs, rowNum) -> new PendingApproval(
						rs.getString("pipeline_id"),
						rs.getString("graph_thread_id"),
						rs.getString("question"),
						rs.getString("report"),
						rs.getString("review_json"),
						rs.getDouble("review_score"),
						rs.getString("reason"),
						ApprovalStatus.valueOf(rs.getString("status")),
						rs.getString("human_feedback"),
						rs.getLong("created_at")),
				pipelineId);
		return rows.isEmpty() ? null : rows.get(0);
	}

	@Override
	public void update(PendingApproval approval) {
		jdbcTemplate.update("""
				UPDATE human_approval_requests
				SET status = ?, human_feedback = ?
				WHERE pipeline_id = ?
				""",
				approval.status().name(),
				approval.humanFeedback(),
				approval.pipelineId());
	}

	@Override
	public List<PendingApproval> listPending() {
		return jdbcTemplate.query(
				"""
						SELECT pipeline_id, graph_thread_id, question, report, review_json,
						       review_score, reason, status, human_feedback, created_at
						FROM human_approval_requests WHERE status = 'PENDING'
						ORDER BY created_at DESC
						""",
				(rs, rowNum) -> new PendingApproval(
						rs.getString("pipeline_id"),
						rs.getString("graph_thread_id"),
						rs.getString("question"),
						rs.getString("report"),
						rs.getString("review_json"),
						rs.getDouble("review_score"),
						rs.getString("reason"),
						ApprovalStatus.valueOf(rs.getString("status")),
						rs.getString("human_feedback"),
						rs.getLong("created_at")));
	}
}