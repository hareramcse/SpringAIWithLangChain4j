package com.hs.research.common.dto;

public record ReviewIssue(
		String type,
		String description,
		String location,
		String suggestion
) {}
