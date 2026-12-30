package com.hs.conditionalworkflow.api.dto;

public record ModerationWorkflowStep(int step, String phase, String graphNode, String title, String detail) {
}