package com.hs.parallelworkflow.workflow.employee;

import static org.bsc.langgraph4j.GraphDefinition.END;
import static org.bsc.langgraph4j.GraphDefinition.START;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.springframework.stereotype.Component;

@Component
public class EmployeeGraphFactory {

	private static final String NODE_YEARLY = "calculate_yearly_salary";
	private static final String NODE_BONUS = "calculate_bonus";
	private static final String NODE_PROJECT = "project_evaluation";
	private static final String NODE_SUMMARY = "summary";

	private final BaseCheckpointSaver checkpointSaver;
	private final AtomicReference<CompiledGraph<EmployeeState>> graph = new AtomicReference<>();

	public EmployeeGraphFactory(BaseCheckpointSaver checkpointSaver) {
		this.checkpointSaver = checkpointSaver;
	}

	public CompiledGraph<EmployeeState> graph() throws GraphStateException {
		CompiledGraph<EmployeeState> cached = graph.get();
		if (cached != null) {
			return cached;
		}
		synchronized (this) {
			cached = graph.get();
			if (cached == null) {
				graph.set(cached = build().compile(CompileConfig.builder().checkpointSaver(checkpointSaver).build()));
			}
			return cached;
		}
	}

	private StateGraph<EmployeeState> build() throws GraphStateException {
		return new StateGraph<>(EmployeeState.SCHEMA, EmployeeState::new)
				.addNode(NODE_YEARLY, node_async(this::calculateYearlySalary))
				.addNode(NODE_BONUS, node_async(this::calculateBonus))
				.addNode(NODE_PROJECT, node_async(this::projectEvaluation))
				.addNode(NODE_SUMMARY, node_async(this::summary))
				.addEdge(START, NODE_YEARLY)
				.addEdge(START, NODE_BONUS)
				.addEdge(START, NODE_PROJECT)
				.addEdge(NODE_YEARLY, NODE_SUMMARY)
				.addEdge(NODE_BONUS, NODE_SUMMARY)
				.addEdge(NODE_PROJECT, NODE_SUMMARY)
				.addEdge(NODE_SUMMARY, END);
	}

	private Map<String, Object> calculateYearlySalary(EmployeeState state) {
		int yearly = state.monthlySalary() * 12;
		return Map.of(EmployeeState.YEARLY_SALARY, yearly);
	}

	private Map<String, Object> calculateBonus(EmployeeState state) {
		int bonus = state.monthlySalary() * 2;
		return Map.of(EmployeeState.BONUS_AMOUNT, bonus);
	}

	private Map<String, Object> projectEvaluation(EmployeeState state) {
		String status = state.completedProjects() >= 5 ? "Excellent" : "Average";
		return Map.of(EmployeeState.PROJECT_STATUS, status);
	}

	private Map<String, Object> summary(EmployeeState state) {
		String text = "Employee %s has a yearly salary of %s and a bonus of %s. Project status is %s."
				.formatted(
						state.employeeName(),
						state.yearlySalary(),
						state.bonusAmount(),
						state.projectStatus());
		return Map.of(EmployeeState.SUMMARY, text);
	}
}