package com.hs.sequentialworkflow.api.dto;

public record TemperatureRunResponse(double tempCelsius, double tempFahrenheit, String weatherStatus) {
}