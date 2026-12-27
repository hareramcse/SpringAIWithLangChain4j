package com.hs.research.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Runnable entry point (research-app). Component scan and JPA metadata cover
 * {@code com.hs.research.*} types shipped from all library modules.
 */
@SpringBootApplication(scanBasePackages = "com.hs.research")
public class SpringAiResearchApplication {

	public static void main(String[] args) {
		SpringApplication.run(SpringAiResearchApplication.class, args);
	}

}
