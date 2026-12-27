package com.hs.research.safety.service.impl;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;

import com.hs.research.safety.security.AuditLog;
import com.hs.research.safety.security.AuditLogRepository;
import com.hs.research.safety.security.TenantContext;
import com.hs.research.safety.service.AuditLogService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogServiceImpl implements AuditLogService {

	private final AuditLogRepository auditRepo;
	private final TenantContext tenantContext;

	@Override
	public void logQuery(String query, String modelUsed, int docsRetrieved,
						 String responseSummary, double cost, long durationMs,
						 boolean guardrailTriggered) {
		AuditLog entry = AuditLog.builder()
				.tenantId(tenantContext.getTenant())
				.action("QUERY")
				.query(truncate(query, 500))
				.modelUsed(modelUsed)
				.documentsRetrieved(docsRetrieved)
				.responseSummary(truncate(responseSummary, 200))
				.estimatedCost(cost)
				.timestamp(Instant.now())
				.durationMs(durationMs)
				.guardrailTriggered(guardrailTriggered)
				.build();

		auditRepo.save(entry);
		log.debug("Audit logged: tenant={}, action=QUERY, model={}, cost=${}",
				entry.getTenantId(), modelUsed, String.format("%.4f", cost));
	}

	@Override
	public void logIngestion(String source, int chunks) {
		AuditLog entry = AuditLog.builder()
				.tenantId(tenantContext.getTenant())
				.action("INGEST")
				.query("Document ingestion: " + source)
				.documentsRetrieved(chunks)
				.timestamp(Instant.now())
				.build();
		auditRepo.save(entry);
	}

	@Override
	public List<AuditLog> getRecentLogs() {
		return auditRepo.findTop50ByOrderByTimestampDesc();
	}

	@Override
	public List<AuditLog> getLogsByTenant(String tenantId) {
		return auditRepo.findByTenantIdOrderByTimestampDesc(tenantId);
	}

	@Override
	public AuditSummary getSummary() {
		long total = auditRepo.count();
		long guardrailEvents = auditRepo.countByGuardrailTriggered(true);
		return new AuditSummary(total, guardrailEvents);
	}

	private String truncate(String text, int maxLength) {
		if (text == null) return null;
		return text.length() <= maxLength ? text : text.substring(0, maxLength) + "...";
	}
}