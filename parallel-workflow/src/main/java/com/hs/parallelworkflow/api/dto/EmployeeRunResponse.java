package com.hs.parallelworkflow.api.dto;

public record EmployeeRunResponse(
		String employeeName,
		int monthlySalary,
		int workingDays,
		int completedProjects,
		int yearlySalary,
		int bonusAmount,
		String projectStatus,
		String summary) {
}