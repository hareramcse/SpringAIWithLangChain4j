package com.hs.research.app.run;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hs.research.common.dto.ResearchResponse;
import com.hs.research.common.dto.ResearchRunStatus;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Repository
@RequiredArgsConstructor
public class JdbcResearchRunStore {

	private final JdbcTemplate jdbcTemplate;
	private final ObjectMapper objectMapper;

	public void insert(String runId, Long workflowId, String phase, String phaseLabel) {
		Instant now = Instant.now();
		jdbcTemplate.update("""
				INSERT INTO research_async_runs (
				    run_id, workflow_id, phase, phase_label, complete, error, result_json, started_at, updated_at)
				VALUES (?, ?, ?, ?, FALSE, NULL, NULL, ?, ?)
				""",
				runId,
				workflowId,
				phase,
				phaseLabel,
				Timestamp.from(now),
				Timestamp.from(now));
	}

	public void updatePhase(String runId, String phase, String phaseLabel, boolean complete) {
		jdbcTemplate.update("""
				UPDATE research_async_runs
				SET phase = ?, phase_label = ?, complete = ?, updated_at = ?
				WHERE run_id = ?
				""",
				phase,
				phaseLabel,
				complete,
				Timestamp.from(Instant.now()),
				runId);
	}

	public void finish(String runId, String phase, String phaseLabel, ResearchResponse result, String error) {
		String json = null;
		if (result != null) {
			try {
				json = objectMapper.writeValueAsString(result);
			} catch (JsonProcessingException e) {
				log.warn("Could not serialize run result for {}: {}", runId, e.getMessage());
			}
		}
		jdbcTemplate.update("""
				UPDATE research_async_runs
				SET phase = ?, phase_label = ?, complete = TRUE, error = ?, result_json = ?, updated_at = ?
				WHERE run_id = ?
				""",
				phase,
				phaseLabel,
				error,
				json,
				Timestamp.from(Instant.now()),
				runId);
	}

	public Optional<ResearchRunStatus> find(String runId) {
		try {
			return Optional.of(jdbcTemplate.queryForObject("""
					SELECT run_id, workflow_id, phase, phase_label, complete, error, result_json
					FROM research_async_runs WHERE run_id = ?
					""",
					(rs, rowNum) -> mapRow(rs.getString("run_id"),
							rs.getString("phase"),
							rs.getString("phase_label"),
							rs.getBoolean("complete"),
							rs.getString("error"),
							rs.getString("result_json")),
					runId));
		} catch (EmptyResultDataAccessException e) {
			return Optional.empty();
		}
	}

	public Optional<Long> findWorkflowId(String runId) {
		try {
			Long id = jdbcTemplate.queryForObject(
					"SELECT workflow_id FROM research_async_runs WHERE run_id = ?",
					Long.class,
					runId);
			return Optional.ofNullable(id);
		} catch (EmptyResultDataAccessException e) {
			return Optional.empty();
		}
	}

	public Optional<String> findActiveRunIdForWorkflow(long workflowId) {
		try {
			String runId = jdbcTemplate.queryForObject("""
					SELECT run_id FROM research_async_runs
					WHERE workflow_id = ? AND complete = FALSE
					ORDER BY updated_at DESC
					LIMIT 1
					""",
					String.class,
					workflowId);
			return Optional.ofNullable(runId);
		} catch (EmptyResultDataAccessException e) {
			return Optional.empty();
		}
	}

	private ResearchRunStatus mapRow(
			String runId,
			String phase,
			String phaseLabel,
			boolean complete,
			String error,
			String resultJson) {
		ResearchResponse result = null;
		if (resultJson != null && !resultJson.isBlank()) {
			try {
				result = objectMapper.readValue(resultJson, ResearchResponse.class);
			} catch (JsonProcessingException e) {
				log.warn("Could not parse stored result for {}: {}", runId, e.getMessage());
			}
		}
		return new ResearchRunStatus(runId, phase, phaseLabel, complete, result, error);
	}
}