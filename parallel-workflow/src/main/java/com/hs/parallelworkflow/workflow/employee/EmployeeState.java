package com.hs.parallelworkflow.workflow.employee;

import java.util.Map;

import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

public class EmployeeState extends AgentState {

	public static final String EMPLOYEE_NAME = "employee_name";
	public static final String MONTHLY_SALARY = "monthly_salary";
	public static final String WORKING_DAYS = "working_days";
	public static final String COMPLETED_PROJECTS = "completed_projects";

	public static final String YEARLY_SALARY = "yearly_salary";
	public static final String BONUS_AMOUNT = "bonus_amount";
	public static final String PROJECT_STATUS = "project_status";
	public static final String SUMMARY = "summary";

	public static final Map<String, Channel<?>> SCHEMA = Map.of(
			EMPLOYEE_NAME, Channels.bare(),
			MONTHLY_SALARY, Channels.bare(),
			WORKING_DAYS, Channels.bare(),
			COMPLETED_PROJECTS, Channels.bare(),
			YEARLY_SALARY, Channels.bare(),
			BONUS_AMOUNT, Channels.bare(),
			PROJECT_STATUS, Channels.bare(),
			SUMMARY, Channels.bare());

	public EmployeeState(Map<String, Object> init) {
		super(init);
	}

	public String employeeName() {
		return value(EMPLOYEE_NAME).map(Object::toString).orElse("");
	}

	public int monthlySalary() {
		return value(MONTHLY_SALARY).map(v -> v instanceof Number n ? n.intValue() : Integer.parseInt(v.toString())).orElse(0);
	}

	public int completedProjects() {
		return value(COMPLETED_PROJECTS).map(v -> v instanceof Number n ? n.intValue() : Integer.parseInt(v.toString())).orElse(0);
	}

	public Integer yearlySalary() {
		return value(YEARLY_SALARY).map(v -> v instanceof Number n ? n.intValue() : Integer.parseInt(v.toString())).orElse(null);
	}

	public Integer bonusAmount() {
		return value(BONUS_AMOUNT).map(v -> v instanceof Number n ? n.intValue() : Integer.parseInt(v.toString())).orElse(null);
	}

	public String projectStatus() {
		return value(PROJECT_STATUS).map(Object::toString).orElse(null);
	}

	public String summary() {
		return value(SUMMARY).map(Object::toString).orElse(null);
	}
}