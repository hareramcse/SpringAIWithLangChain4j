package com.hs.research.workflow.workflow;

import java.util.List;


import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowAuditRepository extends JpaRepository<WorkflowAuditEntry, Long> {

	List<WorkflowAuditEntry> findByWorkflowIdOrderByTimestampAsc(Long workflowId);
}
