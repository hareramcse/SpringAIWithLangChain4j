package com.hs.travel_agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.llm")
public record TravelLlmProperties(boolean enabled) {
}