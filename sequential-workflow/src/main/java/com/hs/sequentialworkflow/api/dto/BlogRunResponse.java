package com.hs.sequentialworkflow.api.dto;

import java.util.List;

public record BlogRunResponse(String title, String outline, String content, List<BlogWorkflowStep> steps) {
}