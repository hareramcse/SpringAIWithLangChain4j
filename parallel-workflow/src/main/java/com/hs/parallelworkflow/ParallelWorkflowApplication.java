package com.hs.parallelworkflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ParallelWorkflowApplication {

	public static void main(String[] args) {
		SpringApplication.run(ParallelWorkflowApplication.class, args);
	}
}