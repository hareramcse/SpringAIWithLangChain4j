package com.hs.parallelworkflow.api.dto;

public record EmployeeRunRequest(
		String employeeName,
		int monthlySalary,
		int workingDays,
		int completedProjects) {
}