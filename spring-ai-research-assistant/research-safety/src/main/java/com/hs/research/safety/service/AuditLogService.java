package com.hs.research.safety.service;

import java.util.List;

import com.hs.research.safety.security.AuditLog;

public interface AuditLogService {

	void logQuery(String query, String modelUsed, int docsRetrieved,
					String responseSummary, double cost, long durationMs,
					boolean guardrailTriggered);

	void logIngestion(String source, int chunks);

	List<AuditLog> getRecentLogs();

	List<AuditLog> getLogsByTenant(String tenantId);

	AuditSummary getSummary();

	record AuditSummary(long totalEvents, long guardrailTriggers) {}
}