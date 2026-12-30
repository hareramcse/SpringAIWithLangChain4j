package com.hs.parallelworkflow.workflow;

import java.util.List;
import java.util.Map;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.stereotype.Service;

import com.hs.parallelworkflow.api.dto.EmployeeRunRequest;
import com.hs.parallelworkflow.api.dto.EmployeeRunResponse;
import com.hs.parallelworkflow.api.dto.EssayRunRequest;
import com.hs.parallelworkflow.api.dto.EssayRunResponse;
import com.hs.parallelworkflow.workflow.employee.EmployeeGraphFactory;
import com.hs.parallelworkflow.workflow.employee.EmployeeState;
import com.hs.parallelworkflow.workflow.essay.EssayGraphFactory;
import com.hs.parallelworkflow.workflow.essay.EssayState;

@Service
public class ParallelWorkflowService {

	private final GraphInvoker invoker;
	private final EmployeeGraphFactory employeeGraphFactory;
	private final EssayGraphFactory essayGraphFactory;

	public ParallelWorkflowService(
			GraphInvoker invoker,
			EmployeeGraphFactory employeeGraphFactory,
			EssayGraphFactory essayGraphFactory) {
		this.invoker = invoker;
		this.employeeGraphFactory = employeeGraphFactory;
		this.essayGraphFactory = essayGraphFactory;
	}

	public EmployeeRunResponse runEmployee(EmployeeRunRequest request) throws GraphStateException {
		EmployeeState state = invoker.invoke(
				employeeGraphFactory.graph(),
				Map.of(
						EmployeeState.EMPLOYEE_NAME, request.employeeName(),
						EmployeeState.MONTHLY_SALARY, request.monthlySalary(),
						EmployeeState.WORKING_DAYS, request.workingDays(),
						EmployeeState.COMPLETED_PROJECTS, request.completedProjects()));
		return new EmployeeRunResponse(
				request.employeeName(),
				request.monthlySalary(),
				request.workingDays(),
				request.completedProjects(),
				state.yearlySalary(),
				state.bonusAmount(),
				state.projectStatus(),
				state.summary());
	}

	public EssayRunResponse runEssay(EssayRunRequest request) throws GraphStateException {
		EssayState state = invoker.invoke(essayGraphFactory.graph(), Map.of(EssayState.ESSAY, request.essay()));
		return new EssayRunResponse(
				request.essay(),
				state.languageFeedback(),
				state.analysisFeedback(),
				state.clarityFeedback(),
				state.overallFeedback(),
				List.copyOf(state.individualScores()),
				state.avgScore());
	}
}