package com.hs.research.workflow.service;

import java.util.List;

import com.hs.research.workflow.workflow.WorkflowAuditEntry;
import com.hs.research.workflow.workflow.WorkflowExecution;
public interface ResumableWorkflowService {

	WorkflowResult start(String question);

	WorkflowResult resume(Long workflowId);

	WorkflowExecution getStatus(Long workflowId);

	List<WorkflowAuditEntry> getAuditTrail(Long workflowId);

	record WorkflowResult(Long workflowId, String status, String report, String details) {}
}