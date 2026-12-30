package com.hs.sequentialworkflow.workflow.temperature;

import java.util.Map;

import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

public class TemperatureState extends AgentState {

	public static final String CELSIUS = "temp_celsius";
	public static final String FAHRENHEIT = "temp_fahrenheit";
	public static final String WEATHER_STATUS = "weather_status";

	public static final Map<String, Channel<?>> SCHEMA = Map.of(
			CELSIUS, Channels.bare(),
			FAHRENHEIT, Channels.bare(),
			WEATHER_STATUS, Channels.bare());

	public TemperatureState(Map<String, Object> init) {
		super(init);
	}

	public double celsius() {
		return value(CELSIUS).map(v -> v instanceof Number n ? n.doubleValue() : Double.parseDouble(v.toString())).orElse(0.0);
	}

	public Double fahrenheit() {
		return value(FAHRENHEIT).map(v -> v instanceof Number n ? n.doubleValue() : Double.parseDouble(v.toString())).orElse(null);
	}

	public String weatherStatus() {
		return value(WEATHER_STATUS).map(Object::toString).orElse(null);
	}
}