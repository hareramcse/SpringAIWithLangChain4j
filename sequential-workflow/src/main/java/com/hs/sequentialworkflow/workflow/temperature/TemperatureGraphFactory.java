package com.hs.sequentialworkflow.workflow.temperature;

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
public class TemperatureGraphFactory {

	private static final String NODE_CONVERT = "convert_temp";
	private static final String NODE_LABEL = "label_weather";

	private final BaseCheckpointSaver checkpointSaver;
	private final AtomicReference<CompiledGraph<TemperatureState>> graph = new AtomicReference<>();

	public TemperatureGraphFactory(BaseCheckpointSaver checkpointSaver) {
		this.checkpointSaver = checkpointSaver;
	}

	public CompiledGraph<TemperatureState> graph() throws GraphStateException {
		CompiledGraph<TemperatureState> cached = graph.get();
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

	private StateGraph<TemperatureState> build() throws GraphStateException {
		return new StateGraph<>(TemperatureState.SCHEMA, TemperatureState::new)
				.addNode(NODE_CONVERT, node_async(this::convertTemp))
				.addNode(NODE_LABEL, node_async(this::labelWeather))
				.addEdge(START, NODE_CONVERT)
				.addEdge(NODE_CONVERT, NODE_LABEL)
				.addEdge(NODE_LABEL, END);
	}

	private Map<String, Object> convertTemp(TemperatureState state) {
		double f = Math.round((state.celsius() * 9.0 / 5.0) + 32) * 100.0 / 100.0;
		return Map.of(TemperatureState.FAHRENHEIT, f);
	}

	private Map<String, Object> labelWeather(TemperatureState state) {
		double f = state.fahrenheit() != null ? state.fahrenheit() : 0;
		String status;
		if (f < 50) {
			status = "Cold";
		} else if (f < 77) {
			status = "Mild";
		} else if (f < 95) {
			status = "Hot";
		} else {
			status = "Extreme Heat";
		}
		return Map.of(TemperatureState.WEATHER_STATUS, status);
	}
}