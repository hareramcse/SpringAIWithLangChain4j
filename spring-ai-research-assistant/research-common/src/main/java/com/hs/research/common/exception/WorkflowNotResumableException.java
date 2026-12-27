package com.hs.research.common.exception;

/** Workflow cannot be resumed (e.g. already completed). */
public class WorkflowNotResumableException extends RuntimeException {

	public WorkflowNotResumableException(long workflowId, String state) {
		super(buildMessage(workflowId, state));
	}

	private static String buildMessage(long workflowId, String state) {
		if ("COMPLETED".equals(state)) {
			return "Workflow " + workflowId + " already completed. Use Start workflow for a new question "
					+ "(a new workflow ID). Resume only applies after an interrupted run.";
		}
		if ("CREATED".equals(state)) {
			return "Workflow " + workflowId + " has not started yet. Use Start workflow first.";
		}
		return "Workflow " + workflowId + " cannot be resumed from state " + state + ".";
	}
}