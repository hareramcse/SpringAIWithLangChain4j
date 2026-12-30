package com.hs.sequentialworkflow.workflow;

import java.util.Map;

import org.bsc.langgraph4j.GraphStateException;
import org.springframework.stereotype.Service;

import com.hs.sequentialworkflow.api.dto.BlogRunResponse;
import com.hs.sequentialworkflow.api.dto.QaRunResponse;
import com.hs.sequentialworkflow.api.dto.TemperatureRunResponse;
import com.hs.sequentialworkflow.workflow.blog.BlogGraphFactory;
import com.hs.sequentialworkflow.workflow.blog.BlogState;
import com.hs.sequentialworkflow.workflow.qa.QaGraphFactory;
import com.hs.sequentialworkflow.workflow.qa.QaState;
import com.hs.sequentialworkflow.workflow.temperature.TemperatureGraphFactory;
import com.hs.sequentialworkflow.workflow.temperature.TemperatureState;

@Service
public class SequentialWorkflowService {

	private final GraphInvoker invoker;
	private final TemperatureGraphFactory temperatureGraphFactory;
	private final QaGraphFactory qaGraphFactory;
	private final BlogGraphFactory blogGraphFactory;

	public SequentialWorkflowService(
			GraphInvoker invoker,
			TemperatureGraphFactory temperatureGraphFactory,
			QaGraphFactory qaGraphFactory,
			BlogGraphFactory blogGraphFactory) {
		this.invoker = invoker;
		this.temperatureGraphFactory = temperatureGraphFactory;
		this.qaGraphFactory = qaGraphFactory;
		this.blogGraphFactory = blogGraphFactory;
	}

	public TemperatureRunResponse runTemperature(double celsius) throws GraphStateException {
		TemperatureState state = invoker.invoke(
				temperatureGraphFactory.graph(),
				Map.of(TemperatureState.CELSIUS, celsius));
		return new TemperatureRunResponse(celsius, state.fahrenheit(), state.weatherStatus());
	}

	public QaRunResponse runQa(String question) throws GraphStateException {
		QaState state = invoker.invoke(
				qaGraphFactory.graph(),
				Map.of(QaState.QUESTION, question));
		return new QaRunResponse(question, state.answer());
	}

	public BlogRunResponse runBlog(String title) throws GraphStateException {
		BlogState state = invoker.invoke(
				blogGraphFactory.graph(),
				Map.of(BlogState.TITLE, title));
		return new BlogRunResponse(title, state.outline(), state.content());
	}
}