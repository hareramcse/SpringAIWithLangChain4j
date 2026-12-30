package com.hs.sequentialworkflow.api.dto;

public record BlogWorkflowStep(int step, String phase, String graphNode, String title, String detail) {
}