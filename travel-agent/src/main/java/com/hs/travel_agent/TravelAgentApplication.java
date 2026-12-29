package com.hs.travel_agent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import com.hs.travel_agent.config.TravelLlmProperties;

@SpringBootApplication
@EnableConfigurationProperties(TravelLlmProperties.class)
public class TravelAgentApplication {

	public static void main(String[] args) {
		SpringApplication.run(TravelAgentApplication.class, args);
	}

}
